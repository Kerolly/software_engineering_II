package com.ttvz.kodeling.auth;

import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import com.ttvz.kodeling.users.User;
import com.ttvz.kodeling.users.UserRepository;
import com.ttvz.kodeling.users.UserRole;
import com.ttvz.kodeling.users.UserStatus;
import com.ttvz.kodeling.users.UserSyncService;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
class AdminAccountBootstrap {
    private static final String DEFAULT_DISPLAY_NAME = "Administrator";

    private final AdminBootstrapProperties properties;
    private final FirebaseAdminService firebaseAdminService;
    private final UserRepository userRepository;
    private final UserSyncService userSyncService;
    private final JdbcTemplate jdbcTemplate;

    AdminAccountBootstrap(
        AdminBootstrapProperties properties,
        FirebaseAdminService firebaseAdminService,
        UserRepository userRepository,
        UserSyncService userSyncService,
        JdbcTemplate jdbcTemplate
    ) {
        this.properties = properties;
        this.firebaseAdminService = firebaseAdminService;
        this.userRepository = userRepository;
        this.userSyncService = userSyncService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = FirebaseAuthException.class)
    public void bootstrapAdmin(String email) throws FirebaseAuthException {
        jdbcTemplate.execute("SELECT pg_advisory_xact_lock(260026)");
        Optional<UserRecord> existing =
            firebaseAdminService.findByEmail(email);

        UserRecord account;

        if (existing.isEmpty()) {
            account = firebaseAdminService.createUser(
                email,
                properties.getPassword(),
                DEFAULT_DISPLAY_NAME
            );
        } else {
            account = existing.get();

            Optional<User> localUser =
                userRepository.findLockedByAuthSubject(account.getUid());

            if (localUser.isPresent() && shouldSkip(localUser.get())) {
                return;
            }

            if (account.isDisabled()) {
                throw new IllegalStateException(
                    "Cannot bootstrap a disabled Firebase account"
                );
            }

            firebaseAdminService.changePasswordAndRevoke(
                account.getUid(),
                properties.getPassword()
            );
        }

        String displayName = StringUtils.hasText(account.getDisplayName())
            ? account.getDisplayName()
            : DEFAULT_DISPLAY_NAME;

        userSyncService.syncBootstrapAdmin(
            account.getUid(),
            email,
            displayName,
            Instant.now()
        );
    }

    private boolean shouldSkip(User user) {
        return user.getStatus() == UserStatus.BLOCKED
            || (user.getRole() == UserRole.ADMIN
            && !user.isMustChangePassword());
    }
}
