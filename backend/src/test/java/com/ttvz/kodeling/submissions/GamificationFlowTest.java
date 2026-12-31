package com.ttvz.kodeling.submissions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.ttvz.kodeling.problems.dto.ProblemResponse.TestCase;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/** From a submission to what it earns. Commits like the app does, so everything is deleted afterwards. */
@SpringBootTest(properties = {"FIREBASE_PROJECT_ID=demo-kodeling", "FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099"})
class GamificationFlowTest {
    @MockitoBean
    private Grader grader;

    @MockitoBean(name = "applicationTaskExecutor")
    private ThreadPoolTaskExecutor executor;

    private final JdbcTemplate db;
    private final MockMvc mvc;
    private final ObjectMapper mapper;
    private final String subject = UUID.randomUUID().toString();
    private List<Map<String, Object>> settings;
    private List<Map<String, Object>> badges;
    private UUID user;
    private UUID blockingAdmin;
    private UUID stage;
    private UUID sector;
    private final List<UUID> stages = new ArrayList<>();

    @Autowired
    GamificationFlowTest(JdbcTemplate db, WebApplicationContext context, ObjectMapper mapper) {
        this.db = db;
        this.mapper = mapper;
        this.mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @BeforeEach
    void createCurriculumAndUser() {
        settings = db.queryForList("SELECT key, value FROM app_settings");
        badges = db.queryForList("SELECT code, threshold, enabled FROM badges");
        setting("submissionsPerUserPerMinute", 10);
        user = id("INSERT INTO users (auth_subject, email, display_name) "
            + "VALUES (?, 'player@example.test', 'Player') RETURNING id", subject);
        stage = stage(901);
        sector = sector(stage, 1);
        doAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            return null;
        }).when(executor).execute(any(Runnable.class));
        when(grader.grade(any(), any(), any())).thenAnswer(call -> new Grader.Verdict(
            call.getArgument(0).toString(), Grader.Outcome.COMPLETED, null,
            call.<List<TestCase>>getArgument(2).stream()
                .map(test -> new Grader.Result(test.position(), TestStatus.PASSED, 1, "", null, 1)).toList()));
    }

    // Only this test's rows: `just test` runs against the developer's database.
    @AfterEach
    void deleteOwnRows() {
        for (String table : new String[]{"xp_events", "user_badges", "activity_days", "user_streaks",
            "hint_reveals", "user_stage_unlocks"}) {
            db.update("DELETE FROM " + table + " WHERE user_id = ?", user);
        }
        db.update("DELETE FROM test_results WHERE submission_id IN (SELECT id FROM submissions WHERE user_id = ?)",
            user);
        db.update("DELETE FROM submissions WHERE user_id = ?", user);
        db.update("DELETE FROM users WHERE id = ?", user);
        if (blockingAdmin != null) {
            db.update("DELETE FROM users WHERE id = ?", blockingAdmin);
        }
        for (UUID own : stages) {
            var revisions = db.queryForList("SELECT r.id FROM problem_revisions r "
                + "JOIN problems p ON p.id = r.problem_id JOIN sectors s ON s.id = p.sector_id WHERE s.stage_id = ?",
                UUID.class, own);
            for (UUID revision : revisions) {
                db.update("DELETE FROM hints WHERE problem_revision_id = ?", revision);
                db.update("DELETE FROM test_cases WHERE problem_revision_id = ?", revision);
                UUID problem = id("DELETE FROM problem_revisions WHERE id = ? RETURNING problem_id", revision);
                db.update("DELETE FROM problems WHERE id = ?", problem);
            }
            db.update("DELETE FROM sectors WHERE stage_id = ?", own);
            db.update("DELETE FROM stages WHERE id = ?", own);
        }
        settings.forEach(row -> db.update("UPDATE app_settings SET value = ? WHERE key = ?",
            row.get("value"), row.get("key")));
        badges.forEach(row -> db.update("UPDATE badges SET threshold = ?, enabled = ? WHERE code = ?",
            row.get("threshold"), row.get("enabled"), row.get("code")));
    }

    @Test
    void paysTheFirstSolveOnceLoweredByTheRevealedHints() throws Exception {
        problem(sector, 1, "one", "EASY");
        problem(sector, 2, "two", "EASY");
        perform(post("/api/v1/problems/one/hints/1/reveal"));

        var first = submit("one");
        assertThat(number(first, "$.reward.xpEarned")).isEqualTo(7);
        assertThat(JsonPath.<List<String>>read(first, "$.reward.newBadges[*].code")).containsExactly("KD-01");
        assertThat(number(first, "$.reward.streak")).isEqualTo(1);
        assertThat(number(first, "$.reward.totalXp")).isEqualTo(7);
        assertThat(JsonPath.<String>read(first, "$.reward.rank")).isEqualTo("CADET");
        assertThat(number(first, "$.reward.nextRank.totalXp")).isEqualTo(30);
        assertThat(number(first, "$.reward.rankXp")).isZero();

        perform(post("/api/v1/problems/one/hints/2/reveal"));
        var second = submit("one");
        assertThat(number(second, "$.reward.xpEarned")).isZero();
        assertThat(JsonPath.<List<String>>read(second, "$.reward.newBadges")).isEmpty();

        String progress = perform(get("/api/v1/me/progress"));
        assertThat(number(progress, "$.xp")).isEqualTo(7);
        assertThat(number(progress, "$.level")).isEqualTo(1);
        assertThat(JsonPath.<String>read(progress, "$.nextRank.rank")).isEqualTo("PILOT");
        assertThat(number(progress, "$.activity[0].acceptedCount")).isEqualTo(2);
        assertThat(JsonPath.<List<String>>read(progress, "$.badges[?(@.earnedAt != null)].code"))
            .containsExactly("KD-01");

        setting("pilotTotalXp", 10);
        var promoted = submit("two");
        assertThat(JsonPath.<String>read(promoted, "$.reward.newRank")).isEqualTo("PILOT");
        assertThat(number(promoted, "$.reward.rankXp")).isEqualTo(10);
    }

    @Test
    void capsTheXpOfOneLocalDay() throws Exception {
        db.update("UPDATE users SET time_zone = 'Pacific/Kiritimati' WHERE id = ?", user);
        setting("dailyXpCap", 15);
        for (String slug : new String[]{"one", "two", "three", "four"}) {
            problem(sector, slug.hashCode() & 0xffff, slug, "EASY");
        }

        assertThat(number(submit("one"), "$.reward.xpEarned")).isEqualTo(10);
        assertThat(number(submit("two"), "$.reward.xpEarned")).isEqualTo(5);
        assertThat(number(submit("three"), "$.reward.xpEarned")).isZero();
        db.update("UPDATE xp_events SET awarded_at = awarded_at - INTERVAL '1 day' WHERE user_id = ?", user);
        assertThat(number(submit("four"), "$.reward.xpEarned")).isEqualTo(10);
    }

    @Test
    void recordsTheActivityOnTheDayOfTheUsersTimeZone() throws Exception {
        problem(sector, 1, "one", "EASY");
        // 25 hours apart, so their calendar days never match.
        for (String zone : new String[]{"Pacific/Kiritimati", "Pacific/Pago_Pago"}) {
            db.update("DELETE FROM activity_days WHERE user_id = ?", user);
            db.update("DELETE FROM user_streaks WHERE user_id = ?", user);
            db.update("UPDATE users SET time_zone = ? WHERE id = ?", zone, user);
            submit("one");
            assertThat(JsonPath.<String>read(perform(get("/api/v1/me/progress")), "$.activity[0].day"))
                .isEqualTo(LocalDate.now(ZoneId.of(zone)).toString());
        }
    }

    @Test
    void startsTheCapAtTheUsersLocalMidnight() throws Exception {
        var zone = ZoneId.of("Pacific/Kiritimati");
        db.update("UPDATE users SET time_zone = ? WHERE id = ?", zone.getId(), user);
        setting("dailyXpCap", 10);
        for (int i = 1; i <= 3; i++) {
            problem(sector, i, "p" + i, "EASY");
        }
        var midnight = LocalDate.now(zone).atStartOfDay(zone).toInstant();

        submit("p1");
        moveXpEvents(midnight);
        assertThat(number(submit("p2"), "$.reward.xpEarned")).isZero();
        moveXpEvents(midnight.minusSeconds(1));
        assertThat(number(submit("p3"), "$.reward.xpEarned")).isEqualTo(10);
    }

    @Test
    void grantsOneFreezeAtLevelThreeAndUsesItForAMissedDay() throws Exception {
        problem(sector, 1, "one", "EASY");
        db.update("UPDATE users SET xp = 80 WHERE id = ?", user);
        var today = LocalDate.now(ZoneId.of("UTC"));

        var first = submit("one");
        assertThat(JsonPath.<List<String>>read(first, "$.reward.unlocked[*].type")).containsExactly("STREAK_FREEZE");

        db.update("UPDATE user_streaks SET last_active_day = ? WHERE user_id = ?", today.minusDays(2), user);
        db.update("DELETE FROM activity_days WHERE user_id = ?", user);
        assertThat(number(submit("one"), "$.reward.streak")).isEqualTo(2);
        String progress = perform(get("/api/v1/me/progress"));
        assertThat(JsonPath.<Boolean>read(progress, "$.freezeAvailable")).isFalse();
        assertThat(JsonPath.<List<String>>read(progress, "$.activity[?(@.freezeUsed == true)].day"))
            .containsExactly(today.minusDays(1).toString());

        submit("one");
        assertThat(JsonPath.<Boolean>read(perform(get("/api/v1/me/progress")), "$.freezeAvailable")).isFalse();

        db.update("UPDATE user_streaks SET last_active_day = ? WHERE user_id = ?", today.minusDays(5), user);
        assertThat(number(perform(get("/api/v1/me")), "$.currentStreak")).isZero();
        assertThat(number(perform(get("/api/v1/me")), "$.level")).isEqualTo(3);
        assertThat(number(perform(get("/api/v1/me/progress")), "$.longestStreak")).isEqualTo(2);
    }

    @Test
    void reportsUnlocksAndKeepsTheStageOpen() throws Exception {
        setting("easySolvesToUnlockMedium", 1);
        // Half: the first stage also has the Medium problem, still unsolved.
        setting("previousStageSolvedPercent", 50);
        problem(sector, 1, "one", "EASY");
        var next = stage(902);
        problem(sector(next, 1), 1, "later", "EASY");
        problem(sector, 3, "medium", "MEDIUM");
        perform(post("/api/v1/problems/later/hints/1/reveal"), 403);

        var reward = submit("one");
        assertThat(JsonPath.<List<String>>read(reward, "$.reward.unlocked[*].type"))
            .containsExactly("MEDIUM", "STAGE");
        assertThat(JsonPath.<List<String>>read(reward, "$.reward.unlocked[?(@.stageName)].stageName"))
            .containsExactly("Stage 902");

        assertThat(JsonPath.<List<Integer>>read(reward, "$.reward.unlocked[?(@.type == 'MEDIUM')].problems"))
            .containsExactly(1);

        // A problem added to the earlier stage later does not close the next one again.
        problem(sector, 2, "new", "EASY");
        perform(get("/api/v1/problems/later"));
    }

    @Test
    void awardsEachEnabledBadgeByItsRule() throws Exception {
        db.update("UPDATE badges SET threshold = 1 WHERE code IN ('KD-02', 'KD-03', 'KD-04')");
        db.update("UPDATE badges SET enabled = FALSE WHERE code = 'KD-01'");
        problem(sector, 1, "one", "EASY");

        assertThat(JsonPath.<List<String>>read(submit("one"), "$.reward.newBadges[*].code"))
            .containsExactly("KD-02", "KD-03", "KD-04", "KD-06");
        assertThat(JsonPath.<List<String>>read(submit("one"), "$.reward.newBadges")).isEmpty();
    }

    @Test
    void givesNothingToAUserBlockedWhileGrading() throws Exception {
        problem(sector, 1, "one", "EASY");
        createBlockingAdmin();
        db.update("UPDATE users SET xp = 15 WHERE id = ?", user);
        db.update("INSERT INTO user_streaks (user_id, current_streak, longest_streak, last_active_day) "
            + "VALUES (?, 3, 3, CURRENT_DATE - 1)", user);
        var streakBefore = db.queryForMap("SELECT * FROM user_streaks WHERE user_id = ?", user);
        doAnswer(call -> {
            changeStatus("block");
            return new Grader.Verdict(call.getArgument(0).toString(), Grader.Outcome.COMPLETED, null,
                List.of(new Grader.Result(1, TestStatus.PASSED, 1, "", null, 1)));
        }).when(grader).grade(any(), any(), any());

        perform(post("/api/v1/submissions").contentType(MediaType.APPLICATION_JSON).content(body("one")), 202);

        assertThat(db.queryForObject("SELECT status FROM submissions WHERE user_id = ?", String.class,
            user)).isEqualTo("ACCEPTED");
        assertThat(db.queryForObject("SELECT count(*) FROM xp_events WHERE user_id = ?", Long.class, user)).isZero();
        assertThat(db.queryForObject("SELECT xp FROM users WHERE id = ?", Integer.class, user)).isEqualTo(15);
        assertThat(db.queryForMap("SELECT * FROM user_streaks WHERE user_id = ?", user)).isEqualTo(streakBefore);
        assertThat(db.queryForObject("SELECT reward IS NULL FROM submissions WHERE user_id = ?",
            Boolean.class, user)).isTrue();
    }

    @Test
    void blockAndUnblockTakeEffectWithTheSameBearer() throws Exception {
        problem(sector, 1, "one", "EASY");
        db.update("INSERT INTO user_streaks (user_id) VALUES (?)", user);
        createBlockingAdmin();
        Instant now = Instant.now();
        String bearer = "Bearer " + new PlainJWT(new JWTClaimsSet.Builder().subject(subject)
            .audience("demo-kodeling").issuer("https://securetoken.google.com/demo-kodeling")
            .issueTime(Date.from(now.minusSeconds(1))).expirationTime(Date.from(now.plusSeconds(300)))
            .claim("auth_time", now.minusSeconds(5).getEpochSecond()).claim("email", "player@example.test")
            .claim("name", "Player").build()).serialize();
        mvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk());
        changeStatus("block");
        mvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/submissions").header(HttpHeaders.AUTHORIZATION, bearer)
            .contentType(MediaType.APPLICATION_JSON).content(body("one"))).andExpect(status().isForbidden());
        assertThat(db.queryForObject("SELECT count(*) FROM submissions WHERE user_id = ?", Long.class, user)).isZero();
        assertThat(db.queryForObject("SELECT count(*) FROM xp_events WHERE user_id = ?", Long.class, user)).isZero();
        assertThat(db.queryForObject("SELECT xp FROM users WHERE id = ?", Integer.class, user)).isZero();
        changeStatus("unblock");
        mvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk());
    }

    private void createBlockingAdmin() {
        blockingAdmin = id("INSERT INTO users (auth_subject, email, display_name, role) "
            + "VALUES (?, 'admin@example.test', 'Admin', 'ADMIN') RETURNING id", "admin-" + subject);
    }

    private void changeStatus(String action) throws Exception {
        mvc.perform(post("/api/v1/admin/users/" + user + "/" + action).with(jwt().jwt(token ->
            token.subject("admin-" + subject).claim("email", "admin@example.test")))).andExpect(status().isNoContent());
    }

    private void moveXpEvents(Instant at) {
        db.update("UPDATE xp_events SET awarded_at = ? WHERE user_id = ?", Timestamp.from(at), user);
    }

    private String body(String slug) {
        return mapper.writeValueAsString(Map.of("problemSlug", slug, "language", "PYTHON", "code", "x = 1"));
    }

    private String submit(String slug) throws Exception {
        String created = perform(post("/api/v1/submissions").contentType(MediaType.APPLICATION_JSON)
            .content(body(slug)), 202);
        return perform(get("/api/v1/submissions/" + JsonPath.<String>read(created, "$.id")));
    }

    private String perform(MockHttpServletRequestBuilder request)
        throws Exception {
        return perform(request, 200);
    }

    private String perform(MockHttpServletRequestBuilder request,
                           int expected) throws Exception {
        return mvc.perform(request.with(jwt().jwt(token -> token.subject(subject))))
            .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
    }

    private static int number(String json, String path) {
        return JsonPath.<Integer>read(json, path);
    }

    private void setting(String key, int value) {
        db.update("UPDATE app_settings SET value = ? WHERE key = ?", Integer.toString(value), key);
    }

    private UUID stage(int position) {
        UUID created = id("INSERT INTO stages (language_id, name, position, status) "
            + "SELECT id, ?, ?, 'LIVE' FROM languages WHERE code = 'PYTHON' RETURNING id",
            "Stage " + position, position);
        stages.add(created);
        return created;
    }

    private UUID sector(UUID parent, int position) {
        return id("INSERT INTO sectors (stage_id, name, position) VALUES (?, 'S', ?) RETURNING id", parent, position);
    }

    private void problem(UUID parent, int position, String slug, String difficulty) {
        UUID problem = id("INSERT INTO problems (sector_id, position, slug, status) "
            + "VALUES (?, ?, ?, 'PUBLISHED') RETURNING id", parent, position, slug);
        UUID revision = id("INSERT INTO problem_revisions (problem_id, revision_number, status, title, difficulty, "
            + "published_at) VALUES (?, 1, 'PUBLISHED', 'T', ?, now()) RETURNING id", problem, difficulty);
        db.update("INSERT INTO test_cases (problem_revision_id, position, args, expected) "
            + "VALUES (?, 1, '[]', '1')", revision);
        db.update("INSERT INTO hints (problem_revision_id, position, text) VALUES (?, 1, 'a'), (?, 2, 'b')",
            revision, revision);
    }

    private UUID id(String sql, Object... args) {
        return db.queryForObject(sql, UUID.class, args);
    }
}
