package com.ttvz.kodeling.users;

import com.ttvz.kodeling.common.exception.BadRequestException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;

@Service
public class UserSyncService {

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
        if (!hasProfileText(email) || !hasProfileText(displayName)) {
            throw new BadRequestException(
                "Email and display name are required"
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

    private static boolean hasProfileText(String value) {
        // Preserve the original trim-based validation and store the supplied text verbatim.
        return value != null && StringUtils.hasLength(value.trim());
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
