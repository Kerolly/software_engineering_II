package com.ttvz.kodeling.users;

import com.ttvz.kodeling.common.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;

@SpringBootTest
@Transactional
 class UserSyncServiceTest {

    private final UserSyncService userSyncService;
    private final UserRepository userRepository;
    private final UserStreakRepository userStreakRepository;

    @Autowired
    UserSyncServiceTest(
        UserSyncService userSyncService,
        UserRepository userRepository,
        UserStreakRepository userStreakRepository
    ) {
        this.userSyncService = userSyncService;
        this.userRepository = userRepository;
        this.userStreakRepository = userStreakRepository;
    }

    @Test
    void createsUserOnFirstLogin() {
        // Arrange
        String authSubject = UUID.randomUUID().toString();
        String email = "test@example.com";
        String displayName = "Test User";

        // Act
        User user = userSyncService.sync(
            authSubject, email, displayName, true
        );

        // Assert
        assertThat(user.getId()).isNotNull();
        assertThat(user.getId().version()).isEqualTo(7);
        assertThat(user.getAuthSubject()).isEqualTo(authSubject);
        assertThat(user.getEmail()).isEqualTo(email);
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.getDisplayName()).isEqualTo(displayName);
        assertThat(user.getRole()).isEqualTo(UserRole.USER);
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.getTimeZone()).isEqualTo("UTC");
        assertThat(user.getXp()).isZero();
        assertThat(user.getLevel()).isEqualTo(1);
        assertThat(user.isMustChangePassword()).isFalse();
        assertThat(user.getCreatedAt()).isNotNull();
    }

    @Test
    void createsInitialStreakOnFirstLogin() {
        String authSubject = UUID.randomUUID().toString();

        User user = userSyncService.sync(
            authSubject, "test@example.com", "Test User", false
        );

        UserStreak streak = userStreakRepository
            .findById(user.getId())
            .orElseThrow();

        assertThat(streak.getUserId()).isEqualTo(user.getId());
        assertThat(streak.getCurrentStreak()).isZero();
        assertThat(streak.getLongestStreak()).isZero();
        assertThat(streak.getFreezesAvailable()).isZero();
        assertThat(streak.getLastActiveDay()).isNull();
    }

    @Test
    void returnsExistingUserOnRepeatedLogin() {
        String authSubject = UUID.randomUUID().toString();

        User first = userSyncService.sync(
            authSubject, "test@example.com", "Test User", false
        );

        User second = userSyncService.sync(
            authSubject, "test@example.com", "Another Name", false
        );

        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(second.getDisplayName()).isEqualTo("Test User");

        assertThat(userRepository.findByAuthSubject(authSubject))
            .isPresent();
    }

    @Test
    void rejectsMissingEmail() {
        String authSubject = UUID.randomUUID().toString();

        assertThatThrownBy(() ->
            userSyncService.sync(authSubject, null, "Test User", false)
        ).isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsMissingDisplayName() {
        String authSubject = UUID.randomUUID().toString();

        assertThatThrownBy(() ->
            userSyncService.sync(authSubject, "test@example.com", "", false)
        ).isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsControlCharactersAndTooLongText() {
        String authSubject = UUID.randomUUID().toString();
        String longEmail = "a".repeat(250) + "@example.com";

        for (String name : new String[] {"a\u0000b", "a\nb", "a".repeat(101)}) {
            assertThatThrownBy(() ->
                userSyncService.sync(authSubject, "test@example.com", name, false)
            ).isInstanceOf(BadRequestException.class);
        }

        assertThatThrownBy(() ->
            userSyncService.sync(authSubject, longEmail, "Test User", false)
        ).isInstanceOf(BadRequestException.class);

        assertThat(userSyncService.sync(authSubject, "test@example.com", "a".repeat(100), false).getId()).isNotNull();
    }

}
