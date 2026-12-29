package com.ttvz.kodeling.users;

import com.ttvz.kodeling.common.exception.BadRequestException;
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

    public UserSyncService(
        UserRepository userRepository,
        UserStreakRepository userStreakRepository
    ) {
        this.userRepository = userRepository;
        this.userStreakRepository = userStreakRepository;
    }

    @Transactional
    public User sync(String authSubject, String email, String displayName) {
        return userRepository.findByAuthSubject(authSubject)
            .orElseGet(() -> createUser(authSubject, email, displayName));
    }

    private User createUser(
        String authSubject,
        String email,
        String displayName
    ) {
        if (!isProfileText(email, MAX_EMAIL_LENGTH) || !isProfileText(displayName, MAX_DISPLAY_NAME_LENGTH)) {
            throw new BadRequestException(
                "A valid email and display name are required"
            );
        }

        int inserted = userRepository.insertIfAbsent(
            authSubject,
            email,
            displayName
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
                displayName
            ));

        user.markForAdminBootstrap(authNotBefore);
    }
}
