package com.ttvz.kodeling.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.ttvz.kodeling.users.User;
import com.ttvz.kodeling.users.UserRepository;
import com.ttvz.kodeling.users.UserRole;
import com.ttvz.kodeling.users.UserStreakRepository;
import com.ttvz.kodeling.users.UserSyncService;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@ActiveProfiles("test")
@SpringBootTest(properties = {
    "FIREBASE_PROJECT_ID=demo-kodeling",
    "FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099"
})
class UserAuthorizationTest {

    @Autowired
    private UserSyncService userSyncService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserStreakRepository userStreakRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final MockMvc mockMvc;

    private final String authSubject = UUID.randomUUID().toString();
    private final String adminSubject = UUID.randomUUID().toString();

    @Autowired
    UserAuthorizationTest(WebApplicationContext context) {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    @AfterEach
    void cleanUp() {
        deleteUser(authSubject);
        deleteUser(adminSubject);
    }

    @Test
    void protectedRequestCreatesLocalUserAndStreak() throws Exception {
        mockMvc.perform(get("/api/v1/nope")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
            .andExpect(status().isNotFound());

        User user = userRepository.findByAuthSubject(authSubject)
            .orElseThrow();

        assertThat(user.getRole()).isEqualTo(UserRole.USER);
        assertThat(userStreakRepository.existsById(user.getId()))
            .isTrue();
    }

    @Test
    void protectedRequestCreatesVerifiedUser() throws Exception {
        requestWithEmail("test@example.com", true);
        assertThat(userRepository.findByAuthSubject(authSubject).orElseThrow().isEmailVerified()).isTrue();
    }

    @ParameterizedTest
    @MethodSource("unverifiedEmails")
    void synchronizesVerificationOfTheStoredAddress(String email, Object claim) throws Exception {
        User user = createUser(authSubject);
        assertThat(user.isEmailVerified()).isFalse();

        requestWithEmail("Test@Example.com", true);
        assertThat(userRepository.findById(user.getId()).orElseThrow().isEmailVerified()).isTrue();

        requestWithEmail(email, claim);
        User updated = userRepository.findById(user.getId()).orElseThrow();
        assertThat(updated.isEmailVerified()).isFalse();
        assertThat(updated.getEmail()).isEqualTo("test@example.com");
    }

    private static Stream<Arguments> unverifiedEmails() {
        return Stream.of(
            Arguments.of("other@example.com", true),
            Arguments.of(null, true),
            Arguments.of("test@example.com", null),
            Arguments.of("test@example.com", false),
            Arguments.of("test@example.com", "true")
        );
    }

    private void requestWithEmail(String email, Object claim) throws Exception {
        mockMvc.perform(get("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false, email, claim)))
            .andExpect(status().isOk());
    }

    @Test
    void publicRequestDoesNotCreateLocalUser() throws Exception {
        mockMvc.perform(get("/api/v1/ping")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
            .andExpect(status().isOk());

        assertThat(userRepository.findByAuthSubject(authSubject))
            .isEmpty();
    }

    @Test
    void firebaseAdminClaimDoesNotGrantAdminAccess() throws Exception {
        mockMvc.perform(get("/api/v1/admin/example")
                .header(HttpHeaders.AUTHORIZATION, testBearer(true)))
            .andExpect(status().isForbidden());

        User user = userRepository.findByAuthSubject(authSubject)
            .orElseThrow();

        assertThat(user.getRole()).isEqualTo(UserRole.USER);
    }

    @Test
    void databaseAdminRoleGrantsAdminAccess() throws Exception {
        createAdmin(authSubject);

        mockMvc.perform(get("/api/v1/admin/example")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
            .andExpect(status().isNotFound());
    }

    @Test
    void promotionAndDemotionApplyOnTheNextRequestWithTheSameBearer() throws Exception {
        String path = "/api/v1/admin/users";
        String operatorEmail = "operator@example.test";
        User operator = userSyncService.sync(adminSubject, operatorEmail, "Operator", false);
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", operator.getId());
        String actorBearer = testBearer(adminSubject, false, operatorEmail, null);
        String targetBearer = testBearer(false);
        mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, targetBearer)).andExpect(status().isForbidden());
        User target = userRepository.findByAuthSubject(authSubject).orElseThrow();
        assertThat(target.isEmailVerified()).isFalse();
        String rolePath = path + "/" + target.getId() + "/role";
        mockMvc.perform(patch(rolePath).header(HttpHeaders.AUTHORIZATION, actorBearer)
            .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
            .andExpect(status().isNoContent());
        mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, targetBearer)).andExpect(status().isOk());
        mockMvc.perform(patch(rolePath).header(HttpHeaders.AUTHORIZATION, actorBearer)
            .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
            .andExpect(status().isNoContent());
        mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, targetBearer)).andExpect(status().isForbidden());
    }

    @Test
    void adminRoleDoesNotFollowAChangedEmailAddress() throws Exception {
        User admin = createAdmin(authSubject);

        jdbcTemplate.update(
            "UPDATE users SET email = 'admin@example.com' WHERE id = ?",
            admin.getId()
        );

        // The token still carries test@example.com.
        for (String path : new String[] {"/api/v1/admin/example", "/api/v1/me"}) {
            mockMvc.perform(get(path)
                    .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type")
                    .value("https://kodeling/errors/forbidden"));
        }

        requirePasswordChange(admin);

        mockMvc.perform(post("/api/v1/me/password")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type")
                .value("https://kodeling/errors/forbidden"));
    }

    @Test
    void blockedUserCannotAccessProtectedRoutes() throws Exception {
        User user = createUser(authSubject);
        User admin = createAdmin(adminSubject);

        String bearer = testBearer(false);

        mockMvc.perform(get("/api/v1/nope")
                .header(HttpHeaders.AUTHORIZATION, bearer))
            .andExpect(status().isNotFound());

        blockUser(user, admin);

        mockMvc.perform(get("/api/v1/nope")
                .header(HttpHeaders.AUTHORIZATION, bearer))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type")
                .value("https://kodeling/errors/forbidden"))
            .andExpect(jsonPath("$.blockedReason").doesNotExist());
    }

    @Test
    void blockedAdminCannotAccessPasswordEndpoint() throws Exception {
        User user = createAdmin(authSubject);
        User admin = createAdmin(adminSubject);

        requirePasswordChange(user);
        blockUser(user, admin);

        mockMvc.perform(post("/api/v1/me/password")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type")
                .value("https://kodeling/errors/forbidden"));
    }

    @Test
    void requiredPasswordChangePreventsProtectedAccess() throws Exception {
        User admin = createAdmin(authSubject);

        requirePasswordChange(admin);

        mockMvc.perform(get("/api/v1/nope")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type")
                .value("https://kodeling/errors/password-change-required"));

        mockMvc.perform(get("/api/v1/admin/example")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type")
                .value("https://kodeling/errors/password-change-required"));
    }

    @Test
    void requiredPasswordChangeAllowsOnlyPostPasswordEndpoint()
        throws Exception {

        User admin = createAdmin(authSubject);

        requirePasswordChange(admin);

        mockMvc.perform(post("/api/v1/me/password")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
            .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/me/password")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type")
                .value("https://kodeling/errors/password-change-required"));
    }

    @Test
    void missingProfileClaimsPreventUserCreation() throws Exception {
        mockMvc.perform(get("/api/v1/nope")
                .header(HttpHeaders.AUTHORIZATION, testBearer(false, null, null)))
            .andExpect(status().isBadRequest());

        assertThat(userRepository.findByAuthSubject(authSubject))
            .isEmpty();
    }

    private User createUser(String subject) {
        return userSyncService.sync(
            subject,
            "test@example.com",
            "Test User",
            false
        );
    }

    private User createAdmin(String subject) {
        User user = createUser(subject);

        jdbcTemplate.update(
            "UPDATE users SET role = 'ADMIN' WHERE id = ?",
            user.getId()
        );

        return userRepository.findById(user.getId()).orElseThrow();
    }

    private void blockUser(User user, User admin) {
        jdbcTemplate.update("""
            UPDATE users
            SET status = 'BLOCKED',
                blocked_reason = 'Test block reason',
                blocked_by = ?,
                blocked_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """,
            admin.getId(),
            user.getId()
        );
    }

    private void requirePasswordChange(User user) {
        jdbcTemplate.update(
            "UPDATE users SET must_change_password = TRUE WHERE id = ?",
            user.getId()
        );
    }

    private void deleteUser(String subject) {
        userRepository.findByAuthSubject(subject)
            .ifPresent(user -> {
                userStreakRepository.deleteById(user.getId());
                userRepository.deleteById(user.getId());
            });
    }

    private String testBearer(boolean adminClaim) {
        return testBearer(adminClaim, "test@example.com", null);
    }

    private String testBearer(
        boolean adminClaim,
        String email,
        Object emailVerified
    ) {
        return testBearer(authSubject, adminClaim, email, emailVerified);
    }

    private String testBearer(String subject, boolean adminClaim, String email, Object emailVerified) {
        Instant now = Instant.now();

        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
            .subject(subject)
            .audience("demo-kodeling")
            .issuer("https://securetoken.google.com/demo-kodeling")
            .issueTime(Date.from(now.minusSeconds(30)))
            .expirationTime(Date.from(now.plusSeconds(300)))
            .claim("auth_time", now.minusSeconds(60).getEpochSecond())
            .claim("admin", adminClaim);

        if (email != null) {
            builder.claim("email", email).claim("name", "Test User");
        }
        if (emailVerified != null) {
            builder.claim("email_verified", emailVerified);
        }

        return "Bearer " + new PlainJWT(builder.build()).serialize();
    }

    @Test
    void rejectsAuthenticationOlderThanAllowedTimestamp() throws Exception {
        User admin = createAdmin(authSubject);

        String bearer = testBearer(false);

        mockMvc.perform(get("/api/v1/admin/example")
                .header(HttpHeaders.AUTHORIZATION, bearer))
            .andExpect(status().isNotFound());

        jdbcTemplate.update("""
        UPDATE users
        SET auth_not_before = CURRENT_TIMESTAMP
        WHERE id = ?
        """, admin.getId());

        mockMvc.perform(get("/api/v1/admin/example")
                .header(HttpHeaders.AUTHORIZATION, bearer))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/me/password")
                .header(HttpHeaders.AUTHORIZATION, bearer))
            .andExpect(status().isUnauthorized());
    }
}
