package com.ttvz.kodeling.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import com.ttvz.kodeling.users.User;
import com.ttvz.kodeling.users.UserRepository;
import com.ttvz.kodeling.users.UserRole;
import com.ttvz.kodeling.users.UserStreakRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
    "ADMIN_BOOTSTRAP_EMAILS=first@example.test,second@example.test",
    "ADMIN_BOOTSTRAP_PASSWORD=bootstrap-test-secret"
})
class AdminBootstrapTransactionTest {
    private static final String FIRST = "first@example.test";
    private static final String SECOND = "second@example.test";
    private final String firstUid = UUID.randomUUID().toString();
    private final String secondUid = UUID.randomUUID().toString();

    @MockitoBean
    private FirebaseAdminService firebase;

    @Autowired
    private UserRepository users;

    @Autowired
    private UserStreakRepository streaks;

    @AfterEach
    void removeFixtures() {
        for (String uid : List.of(firstUid, secondUid)) {
            users.findByAuthSubject(uid).ifPresent(user -> {
                streaks.deleteById(user.getId());
                users.deleteById(user.getId());
            });
        }
    }

    @Test
    void firstAdminRemainsCommittedWhenTheSecondFailsAndBootstrapCanResume(
        @Autowired AdminBootstrapProperties properties, @Autowired AdminAccountBootstrap accounts
    ) throws Exception {
        AdminBootstrapService runner = new AdminBootstrapService(properties, mock(FirebaseConfiguration.class),
            mock(FirebaseEmulatorReadiness.class), accounts);
        UserRecord firstAccount = mock(UserRecord.class);
        UserRecord secondAccount = mock(UserRecord.class);
        when(firstAccount.getUid()).thenReturn(firstUid);
        when(secondAccount.getUid()).thenReturn(secondUid);
        when(firebase.findByEmail(FIRST)).thenReturn(Optional.empty()).thenReturn(Optional.of(firstAccount));
        when(firebase.findByEmail(SECOND)).thenThrow(mock(FirebaseAuthException.class))
            .thenReturn(Optional.empty());
        when(firebase.createUser(eq(FIRST), anyString(), anyString())).thenReturn(firstAccount);
        when(firebase.createUser(eq(SECOND), anyString(), anyString())).thenReturn(secondAccount);

        assertThatThrownBy(() -> runner.run(null)).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Firebase admin bootstrap failed");

        User first = users.findByAuthSubject(firstUid).orElseThrow();
        assertThat(first.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(streaks.existsById(first.getId())).isTrue();
        assertThat(users.findByAuthSubject(secondUid)).isEmpty();

        runner.run(null);

        assertThat(users.findByAuthSubject(firstUid).orElseThrow().getId()).isEqualTo(first.getId());
        User second = users.findByAuthSubject(secondUid).orElseThrow();
        assertThat(second.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(streaks.existsById(second.getId())).isTrue();
    }
}
