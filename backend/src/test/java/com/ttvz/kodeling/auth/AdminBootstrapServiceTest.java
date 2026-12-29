package com.ttvz.kodeling.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import com.ttvz.kodeling.users.User;
import com.ttvz.kodeling.users.UserRepository;
import com.ttvz.kodeling.users.UserRole;
import com.ttvz.kodeling.users.UserStatus;
import com.ttvz.kodeling.users.UserSyncService;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapServiceTest {

    private static final String EMAIL = "admin@example.com";
    private static final String PASSWORD = "sample-test-password";
    private static final String UID = "firebase-admin";

    @Mock
    private FirebaseConfiguration firebaseConfiguration;

    @Mock
    private FirebaseAdminService firebaseAdminService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserSyncService userSyncService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private FirebaseEmulatorReadiness readiness;

    @Test
    void skipsBootstrapWhenNoEmailsConfigured() {
        run("", "");

        verifyNoInteractions(
            firebaseAdminService,
            userRepository,
            userSyncService,
            jdbcTemplate,
            readiness
        );
    }

    @Test
    void rejectsPlaceholderPasswordInProduction() {
        assertThatThrownBy(() ->
            run(EMAIL, "change-me-now")
        ).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(firebaseAdminService, userSyncService);
    }

    @Test
    void rejectsWeakPassword() {
        assertThatThrownBy(() ->
            run(EMAIL, "short")
        ).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(firebaseAdminService, userSyncService);
    }

    @Test
    void createsMissingAdminAccount() throws Exception {
        UserRecord account = account();

        when(firebaseAdminService.findByEmail(EMAIL))
            .thenReturn(Optional.empty());

        when(firebaseAdminService.createUser(
            EMAIL, PASSWORD, "Administrator"
        )).thenReturn(account);

        run(EMAIL, PASSWORD);

        InOrder order = inOrder(firebaseAdminService, userSyncService);

        verifyNoInteractions(readiness);
        order.verify(firebaseAdminService)
            .createUser(EMAIL, PASSWORD, "Administrator");

        order.verify(userSyncService)
            .syncBootstrapAdmin(
                eq(UID),
                eq(EMAIL),
                eq("Administrator"),
                any(Instant.class)
            );
    }

    @Test
    void replacesAnAccountThatTheBackendDidNotCreate()
        throws Exception {

        UserRecord strangersAccount = account("somebody-else");
        UserRecord account = account();

        when(firebaseAdminService.findByEmail(EMAIL))
            .thenReturn(Optional.of(strangersAccount));

        when(userRepository.findLockedByAuthSubject("somebody-else"))
            .thenReturn(Optional.empty());

        when(firebaseAdminService.createUser(EMAIL, PASSWORD, "Administrator"))
            .thenReturn(account);

        run(EMAIL, PASSWORD);

        InOrder order = inOrder(firebaseAdminService, userSyncService);

        order.verify(firebaseAdminService).deleteUser("somebody-else");
        order.verify(firebaseAdminService)
            .createUser(EMAIL, PASSWORD, "Administrator");

        order.verify(userSyncService)
            .syncBootstrapAdmin(
                eq(UID),
                eq(EMAIL),
                eq("Administrator"),
                any(Instant.class)
            );
    }

    @Test
    void replacesOnlyTheConfiguredAccountWhenItsLocalRoleIsUser() throws Exception {
        User user = new User("somebody-else", EMAIL, "Existing user", Instant.EPOCH);
        UserRecord strangersAccount = account("somebody-else");
        UserRecord account = account();
        when(firebaseAdminService.findByEmail(EMAIL)).thenReturn(Optional.of(strangersAccount));
        when(userRepository.findLockedByAuthSubject("somebody-else")).thenReturn(Optional.of(user));
        when(firebaseAdminService.createUser(EMAIL, PASSWORD, "Administrator")).thenReturn(account);

        run(EMAIL, PASSWORD);

        verify(userRepository).findLockedByAuthSubject("somebody-else");
        verify(firebaseAdminService).findByEmail(EMAIL);
        verify(firebaseAdminService).deleteUser("somebody-else");
        verify(firebaseAdminService).createUser(EMAIL, PASSWORD, "Administrator");
        verify(userSyncService).syncBootstrapAdmin(eq(UID), eq(EMAIL), eq("Administrator"), any(Instant.class));
        verifyNoMoreInteractions(userRepository, firebaseAdminService, userSyncService);
    }

    @Test
    void resetsThePasswordOfAnAdminWhoDidNotChangeItYet() throws Exception {
        User user = mock(User.class);
        UserRecord account = account();
        when(user.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(user.getRole()).thenReturn(UserRole.ADMIN);
        when(user.isMustChangePassword()).thenReturn(true);
        when(firebaseAdminService.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        when(userRepository.findLockedByAuthSubject(UID)).thenReturn(Optional.of(user));

        run(EMAIL, PASSWORD);

        verify(firebaseAdminService).findByEmail(EMAIL);
        verify(firebaseAdminService).changePasswordAndRevoke(UID, PASSWORD);
        verifyNoMoreInteractions(firebaseAdminService);
        verify(userSyncService).syncBootstrapAdmin(eq(UID), eq(EMAIL), eq("Administrator"), any(Instant.class));
    }

    @Test
    void restartsPreserveTheCompletedAdminsPasswordAndSessions() throws Exception {
        User user = mock(User.class);
        UserRecord account = account();

        when(user.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(user.getRole()).thenReturn(UserRole.ADMIN);

        when(firebaseAdminService.findByEmail(EMAIL))
            .thenReturn(Optional.of(account));

        when(userRepository.findLockedByAuthSubject(UID))
            .thenReturn(Optional.of(user));

        run(EMAIL, PASSWORD);
        run(EMAIL, "rotated-bootstrap-test-password");

        verify(firebaseAdminService, times(2)).findByEmail(EMAIL);
        verifyNoMoreInteractions(firebaseAdminService);
        verifyNoInteractions(userSyncService);
    }

    @Test
    void skipsBlockedUser() throws Exception {
        User user = mock(User.class);
        UserRecord account = account();

        when(user.getStatus()).thenReturn(UserStatus.BLOCKED);

        when(firebaseAdminService.findByEmail(EMAIL))
            .thenReturn(Optional.of(account));

        when(userRepository.findLockedByAuthSubject(UID))
            .thenReturn(Optional.of(user));

        run(EMAIL, PASSWORD);

        verify(firebaseAdminService).findByEmail(EMAIL);
        verifyNoMoreInteractions(firebaseAdminService);
        verifyNoInteractions(userSyncService);
    }

    @Test
    void doesNotGrantAdminRoleWhenTheOldAccountCannotBeDeleted()
        throws Exception {

        UserRecord account = account();

        when(firebaseAdminService.findByEmail(EMAIL))
            .thenReturn(Optional.of(account));

        when(userRepository.findLockedByAuthSubject(UID))
            .thenReturn(Optional.empty());

        doThrow(mock(FirebaseAuthException.class))
            .when(firebaseAdminService)
            .deleteUser(UID);

        assertThatThrownBy(() ->
            run(EMAIL, PASSWORD)
        ).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Firebase admin bootstrap failed");

        verifyNoInteractions(userSyncService);
    }

    @Test
    void emulatorMustBeReadyBeforeTakingTheLockOrContactingFirebase() throws Exception {
        when(firebaseConfiguration.isEmulator()).thenReturn(true);
        when(firebaseAdminService.findByEmail(EMAIL)).thenReturn(Optional.empty());
        UserRecord account = account();
        when(firebaseAdminService.createUser(EMAIL, PASSWORD, "Administrator")).thenReturn(account);

        run(EMAIL, PASSWORD);

        InOrder order = inOrder(readiness, jdbcTemplate, firebaseAdminService);
        order.verify(readiness).awaitReady();
        order.verify(jdbcTemplate).execute("SELECT pg_advisory_xact_lock(260026)");
        order.verify(firebaseAdminService).findByEmail(EMAIL);
    }

    @Test
    void unavailableEmulatorPreventsAllBootstrapWork() {
        when(firebaseConfiguration.isEmulator()).thenReturn(true);
        doThrow(new IllegalStateException("Emulator unavailable")).when(readiness).awaitReady();

        assertThatThrownBy(() -> run(EMAIL, PASSWORD)).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(jdbcTemplate, firebaseAdminService, userSyncService);
    }

    @Test
    void acceptsAShorterPasswordOnlyWithTheEmulator() throws Exception {
        assertThatThrownBy(() -> run(EMAIL, "elevenchars"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("at least 12 characters");

        when(firebaseConfiguration.isEmulator()).thenReturn(true);
        assertThatThrownBy(() -> run(EMAIL, "five5"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("at least 6 characters");
        verifyNoInteractions(firebaseAdminService);

        UserRecord account = account();
        when(firebaseAdminService.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(firebaseAdminService.createUser(EMAIL, "sixsix", "Administrator")).thenReturn(account);
        run(EMAIL, "sixsix");
        verify(firebaseAdminService).createUser(EMAIL, "sixsix", "Administrator");
    }

    private UserRecord account() {
        return account(UID);
    }

    private UserRecord account(String uid) {
        UserRecord account = mock(UserRecord.class);

        when(account.getUid()).thenReturn(uid);

        return account;
    }

    private void run(String emails, String password) {
        MockEnvironment environment = new MockEnvironment()
            .withProperty("ADMIN_BOOTSTRAP_EMAILS", emails)
            .withProperty("ADMIN_BOOTSTRAP_PASSWORD", password);

        AdminBootstrapProperties properties =
            new AdminBootstrapProperties(environment);

        AdminAccountBootstrap accounts = new AdminAccountBootstrap(
            properties,
            firebaseAdminService,
            userRepository,
            userSyncService,
            jdbcTemplate
        );

        new AdminBootstrapService(properties, firebaseConfiguration, readiness, accounts)
            .run(new DefaultApplicationArguments());
    }

}
