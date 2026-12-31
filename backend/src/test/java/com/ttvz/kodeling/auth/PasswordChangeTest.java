package com.ttvz.kodeling.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuthException;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.ttvz.kodeling.users.User;
import com.ttvz.kodeling.users.UserRepository;
import com.ttvz.kodeling.users.UserStreakRepository;
import com.ttvz.kodeling.users.UserSyncService;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.WebApplicationContext;

@ActiveProfiles("test")
@SpringBootTest(properties = {
    "FIREBASE_PROJECT_ID=demo-kodeling",
    "FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099",
    "ADMIN_BOOTSTRAP_PASSWORD=bootstrap-test-password"
})
class PasswordChangeTest {

    private static final Instant CHANGE_SECOND = Instant.parse("2026-03-01T10:00:00Z");

    private static final String BOOTSTRAP_PASSWORD =
        "bootstrap-test-password";

    private static final String NEW_PASSWORD =
        "new-administrator-password";

    @MockitoBean
    private FirebaseAdminService firebaseAdminService;

    @MockitoBean
    private Clock clock;

    @MockitoSpyBean
    private FirebaseConfiguration firebaseConfiguration;

    @Autowired
    private UserSyncService userSyncService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserStreakRepository userStreakRepository;

    private final MockMvc mockMvc;

    private final String authSubject = UUID.randomUUID().toString();

    @Autowired
    PasswordChangeTest(WebApplicationContext context) {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    @BeforeEach
    void setClock() {
        when(clock.instant()).thenReturn(CHANGE_SECOND);
    }

    @AfterEach
    void cleanUp() {
        userRepository.findByAuthSubject(authSubject)
            .ifPresent(user -> {
                userStreakRepository.deleteById(user.getId());
                userRepository.deleteById(user.getId());
            });
    }

    @Test
    void commitsBeforeWaitingAndAcceptsFreshSignInImmediatelyAfterSuccess() throws Exception {
        createPendingAdmin();

        Instant cutoff = CHANGE_SECOND.plusSeconds(1);
        AtomicBoolean reachedCutoff = new AtomicBoolean();
        String token = testToken(CHANGE_SECOND, CHANGE_SECOND);

        when(firebaseAdminService.verifyNonRevokedToken(token))
            .thenReturn(authSubject);

        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            when(clock.instant()).thenReturn(cutoff.minusMillis(2))
                .thenAnswer(read -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                    assertThat(currentUser().getAuthNotBefore()).isEqualTo(cutoff);
                    return cutoff.minusMillis(1);
                }).thenAnswer(read -> {
                    reachedCutoff.set(true);
                    return cutoff;
                });
            return null;
        }).when(firebaseAdminService).changePasswordAndRevoke(authSubject, NEW_PASSWORD);

        changePassword(token, NEW_PASSWORD)
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));

        assertThat(reachedCutoff).isTrue();
        InOrder order = inOrder(firebaseAdminService);

        order.verify(firebaseAdminService)
            .verifyNonRevokedToken(token);

        order.verify(firebaseAdminService)
            .changePasswordAndRevoke(authSubject, NEW_PASSWORD);

        User user = currentUser();

        assertThat(user.isMustChangePassword()).isFalse();
        assertThat(user.getAuthNotBefore()).isEqualTo(cutoff);

        mockMvc.perform(get("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isUnauthorized());

        changePassword(token, NEW_PASSWORD)
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + testToken(CHANGE_SECOND, cutoff)))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION,
                "Bearer " + testToken(cutoff, cutoff)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mustChangePassword").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {NEW_PASSWORD, "short", " "})
    void rejectsRevokedTokenBeforeCheckingPasswordStrength(String password) throws Exception {
        createPendingAdmin();

        String token = testToken();

        FirebaseAuthException exception = mock(FirebaseAuthException.class);

        when(exception.getAuthErrorCode())
            .thenReturn(AuthErrorCode.REVOKED_ID_TOKEN);

        when(firebaseAdminService.verifyNonRevokedToken(token))
            .thenThrow(exception);

        changePassword(token, password)
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.type")
                .value("https://kodeling/errors/unauthorized"));

        assertThat(currentUser().isMustChangePassword()).isTrue();

        verify(firebaseAdminService, never())
            .changePasswordAndRevoke(anyString(), anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {NEW_PASSWORD, "short"})
    void rejectsWhenPasswordChangeIsNotRequired(String password) throws Exception {
        userSyncService.sync(
            authSubject,
            "test@example.com",
            "Test User",
            false
        );

        String token = testToken();

        when(firebaseAdminService.verifyNonRevokedToken(token))
            .thenReturn(authSubject);

        changePassword(token, password)
            .andExpect(status().isConflict());

        verify(firebaseAdminService, never())
            .changePasswordAndRevoke(anyString(), anyString());
    }

    @Test
    void rejectsWeakPasswordWithoutExposingIt() throws Exception {
        createPendingAdmin();

        String weakPassword = "bad-9";

        String token = testToken();
        when(firebaseAdminService.verifyNonRevokedToken(token)).thenReturn(authSubject);
        String response = changePassword(token, weakPassword)
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/validation"))
            .andExpect(jsonPath("$.errors[0].field").value("newPassword"))
            .andReturn()
            .getResponse()
            .getContentAsString();

        assertThat(response).doesNotContain(weakPassword);
        assertThat(currentUser().isMustChangePassword()).isTrue();

        verify(firebaseAdminService, never()).changePasswordAndRevoke(anyString(), anyString());
    }

    @Test
    void asksForTwelveCharactersInProductionAndSixWithTheEmulator() throws Exception {
        createPendingAdmin();

        String token = testToken();
        when(firebaseAdminService.verifyNonRevokedToken(token)).thenReturn(authSubject);

        when(firebaseConfiguration.isEmulator()).thenReturn(false);
        changePassword(token, "elevenchars")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.detail").value("New password must contain at least 12 characters"));
        verify(firebaseAdminService, never()).changePasswordAndRevoke(anyString(), anyString());
        assertThat(currentUser().isMustChangePassword()).isTrue();

        when(firebaseConfiguration.isEmulator()).thenReturn(true);
        doAnswer(invocation -> when(clock.instant()).thenReturn(CHANGE_SECOND, CHANGE_SECOND.plusSeconds(1)))
            .when(firebaseAdminService).changePasswordAndRevoke(authSubject, "sixsix");
        changePassword(token, "sixsix").andExpect(status().isNoContent());
        verify(firebaseAdminService).changePasswordAndRevoke(authSubject, "sixsix");
    }

    @Test
    void rejectsBootstrapPasswordReuse() throws Exception {
        createPendingAdmin();

        String token = testToken();

        when(firebaseAdminService.verifyNonRevokedToken(token))
            .thenReturn(authSubject);

        changePassword(token, BOOTSTRAP_PASSWORD)
            .andExpect(status().isBadRequest());

        assertThat(currentUser().isMustChangePassword()).isTrue();

        verify(firebaseAdminService, never())
            .changePasswordAndRevoke(anyString(), anyString());
    }

    @Test
    void preservesPasswordChangeRequirementWhenFirebaseFails()
        throws Exception {

        createPendingAdmin();

        Instant previousAuthNotBefore = currentUser().getAuthNotBefore();

        String token = testToken();

        when(firebaseAdminService.verifyNonRevokedToken(token))
            .thenReturn(authSubject);

        FirebaseAuthException exception = mock(FirebaseAuthException.class);

        doThrow(exception)
            .when(firebaseAdminService)
            .changePasswordAndRevoke(authSubject, NEW_PASSWORD);

        changePassword(token, NEW_PASSWORD)
            .andExpect(status().isServiceUnavailable());

        User user = currentUser();

        assertThat(user.isMustChangePassword()).isTrue();
        assertThat(user.getAuthNotBefore()).isEqualTo(previousAuthNotBefore);
    }

    @Test
    void rejectsMismatchedFirebaseIdentity() throws Exception {
        createPendingAdmin();

        String token = testToken();

        when(firebaseAdminService.verifyNonRevokedToken(token))
            .thenReturn("different-firebase-uid");

        changePassword(token, NEW_PASSWORD)
            .andExpect(status().isUnauthorized());

        assertThat(currentUser().isMustChangePassword()).isTrue();

        verify(firebaseAdminService, never())
            .changePasswordAndRevoke(anyString(), anyString());
    }

    private void createPendingAdmin() {
        userSyncService.syncBootstrapAdmin(
            authSubject,
            "test@example.com",
            "Test Admin",
            CHANGE_SECOND.minusSeconds(120)
        );
    }

    private User currentUser() {
        return userRepository.findByAuthSubject(authSubject)
            .orElseThrow();
    }

    private ResultActions changePassword(String token, String password)
        throws Exception {

        return mockMvc.perform(post("/api/v1/me/password")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newPassword": "%s"}
                """.formatted(password)));
    }

    private String testToken() {
        return testToken(CHANGE_SECOND.minusSeconds(60), CHANGE_SECOND.minusSeconds(30));
    }

    private String testToken(Instant authTime, Instant issuedAt) {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
            .subject(authSubject)
            .audience("demo-kodeling")
            .issuer("https://securetoken.google.com/demo-kodeling")
            .issueTime(Date.from(issuedAt))
            .expirationTime(Date.from(issuedAt.plusSeconds(300)))
            .claim("auth_time", authTime.getEpochSecond())
            .claim("email", "test@example.com")
            .claim("name", "Test User")
            .build();

        return new PlainJWT(claims).serialize();
    }
}
