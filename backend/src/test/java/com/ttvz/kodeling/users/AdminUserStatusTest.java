package com.ttvz.kodeling.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ttvz.kodeling.users.dto.BlockUserRequest;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "ADMIN_BOOTSTRAP_EMAILS= other@example.test , Root@Example.Test ")
@DirtiesContext
class AdminUserStatusTest {
    private static final String SCHEMA = "admin_status_" + UUID.randomUUID().toString().replace("-", "");
    private static final String PATH = "/api/v1/admin/users/{id}/{action}";

    @MockitoSpyBean
    private AdminUserLock adminLock;

    private final MockMvc mvc;
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private UUID admin;
    private UUID learner;

    @Autowired
    AdminUserStatusTest(WebApplicationContext context, JdbcTemplate db, ObjectMapper json) {
        this.mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        this.db = db;
        this.json = json;
    }

    @DynamicPropertySource
    static void useTestSchema(DynamicPropertyRegistry properties) {
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.datasource.hikari.data-source-properties.currentSchema", () -> SCHEMA);
    }

    @AfterAll
    static void removeTestSchema(@Autowired JdbcTemplate db) {
        db.execute("DROP SCHEMA " + SCHEMA + " CASCADE");
    }

    @BeforeEach
    void createUsers() {
        assertThat(db.queryForObject("SELECT current_schema()", String.class)).isEqualTo(SCHEMA);
        admin = account("ADMIN");
        learner = account("USER");
    }

    @Test
    @Transactional
    void optionalReasonAndIdempotentTransitions() throws Exception {
        String boundary = "🚀".repeat(500);
        String withReason = json.writeValueAsString(new BlockUserRequest(boundary));
        for (String body : new String[]{null, "{}", "{\"reason\":null}", withReason}) {
            change(admin, learner, "block", body).andExpect(status().isNoContent()).andExpect(content().string(""));
            var before = db.queryForMap("SELECT * FROM users WHERE id = ?", learner);
            assertThat(before.get("status")).isEqualTo("BLOCKED");
            assertThat(before.get("blocked_reason")).isEqualTo(withReason.equals(body) ? boundary : null);
            assertThat(before.get("blocked_by")).isEqualTo(admin);
            assertThat(before.get("blocked_at")).isNotNull();
            change(admin, learner, "block", "{\"reason\":\"retry\"}").andExpect(status().isNoContent());
            assertThat(db.queryForMap("SELECT * FROM users WHERE id = ?", learner)).isEqualTo(before);
            db.update("UPDATE users SET blocked_note = 'existing note' WHERE id = ?", learner);
            change(admin, learner, "unblock", null).andExpect(status().isNoContent());
            change(admin, learner, "unblock", null).andExpect(status().isNoContent());
            assertActiveWithoutBlock(learner);
        }
    }

    @Test
    @Transactional
    void invalidReasonsAndSelfBlockLeaveTheTargetIntact() throws Exception {
        for (String body : List.of("{\"reason\":\"\"}", "{\"reason\":\"  \\t\"}", "{\"reason\":13}",
            "{\"reason\":\"" + "a".repeat(501) + "\"}")) {
            change(admin, learner, "block", body).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            assertActiveWithoutBlock(learner);
        }
        change(admin, admin, "block", null).andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/conflict"));
        assertActiveWithoutBlock(admin);
    }

    @Test
    @Transactional
    void bothRoutesRequireAdminAndAnExistingTarget() throws Exception {
        for (String action : List.of("block", "unblock")) {
            mvc.perform(post(PATH, admin, action)).andExpect(status().isUnauthorized());
            change(learner, admin, action, null).andExpect(status().isForbidden());
            change(admin, UUID.randomUUID(), action, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("https://kodeling/errors/not-found"));
        }
        assertActiveWithoutBlock(admin);
    }

    @Test
    @Transactional
    void roleChangesRequireAnAdminExistingTargetAndValidRole() throws Exception {
        var before = db.queryForMap("SELECT * FROM users WHERE id = ?", learner);
        mvc.perform(patch(PATH, learner, "role").contentType(MediaType.APPLICATION_JSON)
            .content("{\"role\":\"ADMIN\"}")).andExpect(status().isUnauthorized());
        change(learner, learner, "role", "{\"role\":\"ADMIN\"}").andExpect(status().isForbidden());
        change(admin, UUID.randomUUID(), "role", "{\"role\":\"USER\"}").andExpect(status().isNotFound());
        for (String invalid : new String[]{null, "null", "{}", "{\"role\":null}", "{\"role\":\"MODERATOR\"}",
            "{\"role\":\"admin\"}", "{\"role\":0}", "{\"role\":\"ADMIN\",\"status\":\"ACTIVE\"}"}) {
            change(admin, learner, "role", invalid).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
        assertThat(db.queryForMap("SELECT * FROM users WHERE id = ?", learner)).isEqualTo(before);
    }

    @Test
    @Transactional
    void onlyRoleChangesEvenWhenTheTargetIsBlocked() throws Exception {
        change(admin, learner, "block", "{\"reason\":\"test\"}").andExpect(status().isNoContent());
        db.update("UPDATE users SET xp = 42, email_verified = true, blocked_note = 'note' WHERE id = ?", learner);
        var expected = db.queryForMap("SELECT * FROM users WHERE id = ?", learner);
        for (String role : List.of("ADMIN", "ADMIN", "USER")) {
            change(admin, learner, "role", "{\"role\":\"" + role + "\"}").andExpect(status().isNoContent())
                .andExpect(content().string(""));
            expected.put("role", role);
            assertThat(db.queryForMap("SELECT * FROM users WHERE id = ?", learner)).isEqualTo(expected);
        }
    }

    @Test
    @Transactional
    void selfDemotionRequiresAnotherActiveAdmin() throws Exception {
        UUID other = account("ADMIN");
        change(admin, other, "block", null).andExpect(status().isNoContent());
        var before = db.queryForMap("SELECT * FROM users WHERE id = ?", admin);
        change(admin, admin, "role", "{\"role\":\"USER\"}").andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/conflict"));
        assertThat(db.queryForMap("SELECT * FROM users WHERE id = ?", admin)).isEqualTo(before);
        change(admin, other, "unblock", null).andExpect(status().isNoContent());
        change(admin, admin, "role", "{\"role\":\"USER\"}").andExpect(status().isNoContent());
        assertActiveWithoutBlock(admin);
        assertThat(db.queryForObject("SELECT role FROM users WHERE id = ?", String.class, admin)).isEqualTo("USER");
    }

    @Test
    @Transactional
    void cannotBlockAnotherBootstrapAdministrator() throws Exception {
        UUID root = account("ADMIN");
        db.update("UPDATE users SET email = '  rOoT@example.test  ' WHERE id = ?", root);
        change(admin, root, "block", "{\"reason\":\"review\"}").andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/conflict"));
        assertActiveWithoutBlock(root);
    }

    @Test
    @Transactional
    void canBlockUserWithBootstrapEmail() throws Exception {
        db.update("UPDATE users SET email = '  rOoT@example.test  ' WHERE id = ?", learner);
        change(admin, learner, "block", "{\"reason\":\"review\"}").andExpect(status().isNoContent());
        var row = db.queryForMap("SELECT * FROM users WHERE id = ?", learner);
        assertThat(row.get("role")).isEqualTo("USER");
        assertThat(row.get("status")).isEqualTo("BLOCKED");
        assertThat(row.get("blocked_by")).isEqualTo(admin);
        assertThat(row.get("blocked_reason")).isEqualTo("review");
        assertThat(row.get("blocked_at")).isNotNull();
    }

    @Test
    @Transactional
    void protectsBootstrapAdminsUsingTheirNormalizedLocalEmail() throws Exception {
        UUID root = account("ADMIN");
        db.update("UPDATE users SET email = '  rOoT@example.test  ' WHERE id = ?", root);
        var before = db.queryForMap("SELECT * FROM users WHERE id = ?", root);
        change(admin, root, "role", "{\"role\":\"USER\"}").andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/conflict"));
        assertThat(db.queryForMap("SELECT * FROM users WHERE id = ?", root)).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"block", "role"})
    void concurrentAdminChangesKeepOneActiveAdmin(String secondAction) throws Exception {
        UUID other = account("ADMIN");
        // Both HTTP requests have passed authorization before either transaction acquires the PostgreSQL lock.
        var barrier = new CyclicBarrier(2);
        AdminUserLock lockTarget = AopTestUtils.getUltimateTargetObject(adminLock);
        doAnswer(call -> {
            barrier.await(10, TimeUnit.SECONDS);
            return call.callRealMethod();
        }).when(lockTarget).acquire();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> change(admin, other, "block", null).andReturn().getResponse().getStatus());
            String body = secondAction.equals("role") ? "{\"role\":\"USER\"}" : null;
            var second = pool.submit(() ->
                change(other, admin, secondAction, body).andReturn().getResponse().getStatus());
            int firstStatus = first.get(20, TimeUnit.SECONDS);
            assertThat(List.of(firstStatus, second.get(20, TimeUnit.SECONDS))).containsExactlyInAnyOrder(204, 403);
            UUID winner = firstStatus == 204 ? admin : other;
            UUID loser = firstStatus == 204 ? other : admin;
            assertActiveWithoutBlock(winner);
            if (firstStatus != 204 && secondAction.equals("role")) {
                assertActiveWithoutBlock(loser);
                assertThat(db.queryForObject("SELECT role FROM users WHERE id = ?", String.class, loser))
                    .isEqualTo("USER");
            } else {
                assertThat(db.queryForObject("SELECT blocked_by FROM users WHERE id = ? AND status = 'BLOCKED'"
                    + " AND role = 'ADMIN'", UUID.class, loser)).isEqualTo(winner);
            }
            assertThat(db.queryForObject("SELECT count(*) FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'",
                Long.class)).isOne();
        } finally {
            db.update("DELETE FROM users WHERE id IN (?, ?, ?)", admin, other, learner);
        }
    }

    private UUID account(String role) {
        UUID id = db.queryForObject("SELECT uuidv7()", UUID.class);
        db.update("INSERT INTO users (id, auth_subject, email, display_name, role) VALUES (?, ?, ?, 'Test', ?)",
            id, id.toString(), id + "@example.test", role);
        return id;
    }

    private void assertActiveWithoutBlock(UUID id) {
        var row = db.queryForMap("SELECT * FROM users WHERE id = ?", id);
        assertThat(row.get("status")).isEqualTo("ACTIVE");
        for (String field : List.of("blocked_at", "blocked_by", "blocked_reason", "blocked_note")) {
            assertThat(row.get(field)).as(field).isNull();
        }
    }

    private ResultActions change(UUID actor, UUID target, String action, String body) throws Exception {
        RequestPostProcessor token = jwt().jwt(jwt -> jwt.subject(actor.toString()).claim("email",
            actor + "@example.test"));
        var request = (action.equals("role") ? patch(PATH, target, action) : post(PATH, target, action)).with(token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request);
    }
}
