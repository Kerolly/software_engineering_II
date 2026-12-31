package com.ttvz.kodeling.users;

import com.ttvz.kodeling.common.exception.BadRequestException;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;

@Service
public class UserSyncService {

    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int MAX_DISPLAY_NAME_LENGTH = 100;

    private final UserRepository userRepository;
    private final UserStreakRepository userStreakRepository;
    private final EntityManager entityManager;

    public UserSyncService(
        UserRepository userRepository,
        UserStreakRepository userStreakRepository,
        EntityManager entityManager
    ) {
        this.userRepository = userRepository;
        this.userStreakRepository = userStreakRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public User sync(String authSubject, String email, String displayName, boolean tokenEmailVerified) {
        User user = userRepository.findByAuthSubject(authSubject)
            .orElseGet(() -> createUser(authSubject, email, displayName, tokenEmailVerified));
        boolean verified = tokenEmailVerified && user.hasEmail(email);
        if (user.isEmailVerified() != verified) {
            userRepository.updateEmailVerified(user.getId(), verified);
            // The targeted SQL bypasses JPA. Return the current row to the authorization filter.
            entityManager.refresh(user);
        }
        return user;
    }

    private User createUser(
        String authSubject,
        String email,
        String displayName,
        boolean emailVerified
    ) {
        if (!isProfileText(email, MAX_EMAIL_LENGTH) || !isProfileText(displayName, MAX_DISPLAY_NAME_LENGTH)) {
            throw new BadRequestException(
                "A valid email and display name are required"
            );
        }

        int inserted = userRepository.insertIfAbsent(
            authSubject,
            email,
            displayName,
            emailVerified
        );

        User user = userRepository.findLockedByAuthSubject(authSubject)
            .orElseThrow(() -> new IllegalStateException(
                "User could not be synchronized"
            ));

        if (inserted == 1) {
            userStreakRepository.save(new UserStreak(user));
        }

        return user;
    }

    /** The user chooses this text in the sign-up form or through Firebase's API. It is stored verbatim. */
    private static boolean isProfileText(String value, int maxLength) {
        return value != null && StringUtils.hasLength(value.trim()) && value.length() <= maxLength
            && value.chars().noneMatch(Character::isISOControl);
    }

    @Transactional
    public void syncBootstrapAdmin(
        String authSubject,
        String email,
        String displayName,
        Instant authNotBefore
    ) {
        User user = userRepository.findLockedByAuthSubject(authSubject)
            .orElseGet(() -> createUser(
                authSubject,
                email,
                displayName,
                false
            ));

        user.markForAdminBootstrap(authNotBefore);
    }
}
