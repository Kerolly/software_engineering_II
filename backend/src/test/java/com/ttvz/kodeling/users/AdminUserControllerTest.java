package com.ttvz.kodeling.users;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Transactional
class AdminUserControllerTest {
    private static final String PATH = "/api/v1/admin/users";
    private final String prefix = UUID.randomUUID().toString();
    private final String adminEmail = "admin-" + prefix + "@example.test";
    private final MockMvc mvc;
    private final JdbcTemplate db;
    private UUID admin;

    @Autowired
    AdminUserControllerTest(WebApplicationContext context, JdbcTemplate db) {
        this.mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        this.db = db;
    }

    @BeforeEach
    void createAdmin() {
        admin = account("Administrator", adminEmail, "ADMIN");
    }

    @Test
    void onlyDatabaseAdminsCanReadEitherRoute() throws Exception {
        String email = "learner-" + prefix + "@example.test";
        UUID learner = account("Learner", email, "USER");
        for (String path : List.of(PATH, PATH + "/" + learner)) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            mvc.perform(get(path).with(token(email))).andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            read(path).andExpect(status().isOk());
        }
        read(PATH + "/" + UUID.randomUUID()).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/not-found"));
    }

    @Test
    void searchesNameAndEmailAndPaginatesTheFilteredUsersInStableOrder() throws Exception {
        String name = "Twin-" + prefix;
        UUID a = account(name, "first-" + prefix + "@example.test", "USER");
        UUID b = account(name, "second-" + prefix + "@example.test", "USER");
        UUID blocked = account("Different", name + "@example.test", "USER");
        db.update("UPDATE users SET status = 'BLOCKED', blocked_reason = 'test', blocked_by = ?, "
            + "blocked_at = now() WHERE id = ?", admin, blocked);

        read(PATH + "?search=" + name.toUpperCase(Locale.ROOT)).andExpect(status().isOk())
            .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
            .andExpect(jsonPath("$.totalItems").value(3)).andExpect(jsonPath("$.items.length()").value(3));
        read(PATH + "?search=" + name + "&status=BLOCKED").andExpect(status().isOk())
            .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].id").value(blocked.toString()))
            .andExpect(jsonPath("$.items[0].emailVerified").value(false));
        List<String> ids = List.of(a.toString(), b.toString()).stream().sorted().toList();
        String pages = PATH + "?search=" + name + "&status=ACTIVE&size=1&page=";
        for (int page = 0; page < 2; page++) {
            read(pages + page).andExpect(status().isOk()).andExpect(jsonPath("$.page").value(page))
                .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].id").value(ids.get(page)));
        }
        read(pages + 2).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty())
            .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    void showsTheSameLiveProgressAsMeAndCountsEachAcceptedProblemOnce() throws Exception {
        String email = "pilot-" + prefix + "@example.test";
        UUID learner = account("Pilot", email, "USER");
        db.update("UPDATE users SET xp = 35, time_zone = 'Pacific/Kiritimati', email_verified = true WHERE id = ?",
            learner);
        db.update("""
            INSERT INTO user_streaks (user_id, current_streak, longest_streak, last_active_day, freezes_available)
            VALUES (?, 4, 4, (now() AT TIME ZONE 'Pacific/Kiritimati')::date - 2, 1)
            """, learner);
        addRepeatedSolve(learner);
        String details = PATH + "/" + learner;
        read(details).andExpect(status().isOk()).andExpect(jsonPath("$.level").value(2));
        db.update("UPDATE app_settings SET value = '40' WHERE key = 'pilotTotalXp'");
        mvc.perform(get("/api/v1/me").with(token(email))).andExpect(status().isOk())
            .andExpect(jsonPath("$.xp").value(35)).andExpect(jsonPath("$.level").value(1))
            .andExpect(jsonPath("$.currentStreak").value(4));
        for (String path : List.of(details, PATH + "?search=pilot-" + prefix)) {
            String item = path.equals(details) ? "$" : "$.items[0]";
            read(path).andExpect(status().isOk()).andExpect(jsonPath(item + ".id").value(learner.toString()))
                .andExpect(jsonPath(item + ".displayName").value("Pilot"))
                .andExpect(jsonPath(item + ".email").value(email))
                .andExpect(jsonPath(item + ".role").value("USER")).andExpect(jsonPath(item + ".status").value("ACTIVE"))
                .andExpect(jsonPath(item + ".emailVerified").value(true)).andExpect(jsonPath(item + ".xp").value(35))
                .andExpect(jsonPath(item + ".level").value(1)).andExpect(jsonPath(item + ".currentStreak").value(4))
                .andExpect(jsonPath(item + ".solvedCount").value(1));
        }
        db.update("UPDATE user_streaks SET freezes_available = 0 WHERE user_id = ?", learner);
        read(details).andExpect(status().isOk()).andExpect(jsonPath("$.currentStreak").value(0));
    }

    @Test
    void rejectsInvalidParametersWithProblemDetail() throws Exception {
        for (String suffix : List.of("?page=-1", "?size=0", "?size=101", "?page=text", "?status=UNKNOWN", "/bad-id")) {
            read(PATH + suffix).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
        }
    }

    private UUID account(String name, String email, String role) {
        return db.queryForObject("INSERT INTO users (display_name, email, auth_subject, role) "
            + "VALUES (?, ?, ?, ?) RETURNING id", UUID.class, name, email, email, role);
    }

    private static RequestPostProcessor token(String email) {
        return jwt().jwt(jwt -> jwt.subject(email).claim("email", email).claim("email_verified", true));
    }

    private ResultActions read(String path) throws Exception {
        return mvc.perform(get(path).with(token(adminEmail)));
    }

    private void addRepeatedSolve(UUID learner) {
        UUID stage = db.queryForObject("""
            INSERT INTO stages (language_id, name, position)
            SELECT l.id, 'Test', 1 + coalesce(max(s.position), 0) FROM languages l
            LEFT JOIN stages s ON s.language_id = l.id WHERE l.code = 'PYTHON' GROUP BY l.id RETURNING id
            """, UUID.class);
        UUID sector = db.queryForObject("INSERT INTO sectors (stage_id, name, position) VALUES (?, 'Test', 1) "
            + "RETURNING id", UUID.class, stage);
        UUID problem = db.queryForObject("INSERT INTO problems (sector_id, position) VALUES (?, 1) RETURNING id",
            UUID.class, sector);
        UUID revision = db.queryForObject("INSERT INTO problem_revisions (problem_id, revision_number) "
            + "VALUES (?, 1) RETURNING id", UUID.class, problem);
        db.update("""
            INSERT INTO submissions (user_id, problem_id, problem_revision_id, language, code, status,
                                     tests_total, tests_passed, finished_at)
            SELECT ?, ?, ?, 'PYTHON', '', 'ACCEPTED', 1, 1, now() FROM generate_series(1, 2)
            """, learner, problem, revision);
    }
}
