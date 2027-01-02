package com.ttvz.kodeling.users;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
class UserSyncTransactionTest {

    @Autowired
    private UserSyncService userSyncService;

    @Autowired
    private UserRepository userRepository;

    @MockitoSpyBean
    private UserStreakRepository userStreakRepository;

    private final String authSubject = UUID.randomUUID().toString();

    @AfterEach
    void cleanUp() {
        userRepository.findByAuthSubject(authSubject)
            .ifPresent(user -> {
                userStreakRepository.deleteById(user.getId());
                userRepository.deleteById(user.getId());
            });
    }

    @Test
    void concurrentLoginsReturnSameUser() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Future<UUID> first = executor.submit(() -> {
                ready.countDown();
                start.await();

                return userSyncService.sync(
                    authSubject, "test@example.com", "Test User", false
                ).getId();
            });

            Future<UUID> second = executor.submit(() -> {
                ready.countDown();
                start.await();

                return userSyncService.sync(
                    authSubject, "test@example.com", "Test User", false
                ).getId();
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            UUID firstId = first.get(10, TimeUnit.SECONDS);
            UUID secondId = second.get(10, TimeUnit.SECONDS);

            assertThat(firstId).isEqualTo(secondId);

            User user = userRepository.findByAuthSubject(authSubject)
                .orElseThrow();

            assertThat(user.getId()).isEqualTo(firstId);
            assertThat(userStreakRepository.existsById(firstId)).isTrue();
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS))
                .isTrue();
        }
    }

    @Test
    void rollsBackUserCreationWhenStreakCreationFails() {
        doThrow(new IllegalStateException("Simulated streak failure"))
            .when(userStreakRepository)
            .save(any(UserStreak.class));

        assertThatThrownBy(() ->
            userSyncService.sync(
                authSubject, "test@example.com", "Test User", false
            )
        ).isInstanceOf(IllegalStateException.class);

        assertThat(userRepository.findByAuthSubject(authSubject))
            .isEmpty();
    }

    @Test
    void createsBootstrapAdminWithInitialStreak() {
        Instant authNotBefore = Instant.parse("2026-12-17T10:00:00Z");

        userSyncService.syncBootstrapAdmin(
            authSubject,
            "admin@example.com",
            "Administrator",
            authNotBefore
        );

        userRepository.flush();

        User user = userRepository.findByAuthSubject(authSubject)
            .orElseThrow();

        assertThat(user.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(user.isEmailVerified()).isFalse();
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.isMustChangePassword()).isTrue();
        assertThat(user.getAuthNotBefore()).isEqualTo(authNotBefore);

        assertThat(userStreakRepository.existsById(user.getId()))
            .isTrue();
    }
}
