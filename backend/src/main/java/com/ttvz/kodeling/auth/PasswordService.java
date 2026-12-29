package com.ttvz.kodeling.auth;

import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuthException;
import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.common.exception.PasswordChangeException;
import com.ttvz.kodeling.users.User;
import com.ttvz.kodeling.users.UserRepository;
import com.ttvz.kodeling.users.UserRole;
import com.ttvz.kodeling.users.UserStatus;
import com.ttvz.kodeling.users.dto.ChangePasswordRequest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

@Service
public class PasswordService {

    private final UserRepository userRepository;
    private final FirebaseAdminService firebaseAdminService;
    private final AdminBootstrapProperties properties;
    private final FirebaseConfiguration firebaseConfiguration;
    private final Validator validator;
    private final Clock clock;
    private final TransactionTemplate transaction;

    PasswordService(
        UserRepository userRepository,
        FirebaseAdminService firebaseAdminService,
        AdminBootstrapProperties properties,
        FirebaseConfiguration firebaseConfiguration,
        Validator validator,
        Clock clock,
        PlatformTransactionManager transactionManager
    ) {
        this.userRepository = userRepository;
        this.firebaseAdminService = firebaseAdminService;
        this.properties = properties;
        this.firebaseConfiguration = firebaseConfiguration;
        this.validator = validator;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void changePassword(UUID userId, Jwt jwt, ChangePasswordRequest request) {
        Instant cutoff = transaction.execute(status -> changeAndRevoke(userId, jwt, request));
        // Firebase auth_time has whole-second precision. Release the row lock before waiting.
        try {
            Duration remaining = Duration.between(clock.instant(), cutoff);
            while (remaining.isPositive()) {
                Thread.sleep(remaining);
                remaining = Duration.between(clock.instant(), cutoff);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    private Instant changeAndRevoke(UUID userId, Jwt jwt, ChangePasswordRequest request) {
        User user = userRepository.findLockedById(userId)
            .orElseThrow(PasswordService::unauthorized);

        if (user.getStatus() == UserStatus.BLOCKED) {
            throw new PasswordChangeException(
                HttpStatus.FORBIDDEN,
                "forbidden",
                "Access denied"
            );
        }

        if (!user.getAuthSubject().equals(jwt.getSubject())
            || UserAuthorizationFilter.isAuthenticationTooOld(jwt, user)) {
            throw unauthorized();
        }

        verifyToken(user, jwt);

        if (user.getRole() != UserRole.ADMIN
            || !user.isMustChangePassword()) {
            throw new PasswordChangeException(
                HttpStatus.CONFLICT,
                "conflict",
                "Initial password change is not required"
            );
        }

        validatePassword(request);

        try {
            firebaseAdminService.changePasswordAndRevoke(
                user.getAuthSubject(),
                request.newPassword()
            );
        } catch (FirebaseAuthException ex) {
            throw unavailable();
        }

        Instant authNotBefore = clock.instant()
            .truncatedTo(ChronoUnit.SECONDS)
            .plusSeconds(1);

        user.completeInitialPasswordChange(authNotBefore);
        return authNotBefore;
    }

    private void verifyToken(User user, Jwt jwt) {
        try {
            String verifiedUid = firebaseAdminService
                .verifyNonRevokedToken(jwt.getTokenValue());

            if (!user.getAuthSubject().equals(verifiedUid)) {
                throw unauthorized();
            }

        } catch (FirebaseAuthException ex) {
            AuthErrorCode error = ex.getAuthErrorCode();

            if (error == AuthErrorCode.INVALID_ID_TOKEN
                || error == AuthErrorCode.EXPIRED_ID_TOKEN
                || error == AuthErrorCode.REVOKED_ID_TOKEN
                || error == AuthErrorCode.USER_DISABLED
                || error == AuthErrorCode.USER_NOT_FOUND) {
                throw unauthorized();
            }

            throw unavailable();
        }
    }

    private void validatePassword(ChangePasswordRequest request) {
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }

        int minLength = AdminBootstrapProperties.minPasswordLength(firebaseConfiguration.isEmulator());
        if (request.newPassword().length() < minLength) {
            throw new BadRequestException("New password must contain at least " + minLength + " characters");
        }

        if (!StringUtils.hasText(properties.getPassword())) {
            throw unavailable();
        }

        if (properties.isBootstrapPassword(request.newPassword())) {
            throw new BadRequestException(
                "New password must differ from the bootstrap password"
            );
        }
    }

    private static PasswordChangeException unauthorized() {
        return new PasswordChangeException(
            HttpStatus.UNAUTHORIZED,
            "unauthorized",
            "Valid authentication is required"
        );
    }

    private static PasswordChangeException unavailable() {
        return new PasswordChangeException(
            HttpStatus.SERVICE_UNAVAILABLE,
            "service-unavailable",
            "Password change is temporarily unavailable"
        );
    }
}
