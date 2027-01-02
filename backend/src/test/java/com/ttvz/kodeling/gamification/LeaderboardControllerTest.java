package com.ttvz.kodeling.gamification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "FIREBASE_PROJECT_ID=demo-kodeling")
@DirtiesContext
@Transactional
class LeaderboardControllerTest {
    private static final String SCHEMA = "leaderboard_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String BOARD = "/api/v1/leaderboard";
    private static final Instant NOW = Instant.parse("2026-03-29T22:30:00Z");
    private static final String BUCHAREST = "Europe/Bucharest";

    @DynamicPropertySource
    static void useTestSchema(DynamicPropertyRegistry properties) {
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.datasource.hikari.data-source-properties.currentSchema", () -> SCHEMA);
    }

    @AfterAll
    static void removeTestSchema(@Autowired JdbcTemplate db) {
        db.execute("DROP SCHEMA " + SCHEMA + " CASCADE");
    }

    @MockitoSpyBean
    private GamificationRepository repository;

    private final MockMvc mvc;
    private final JdbcTemplate db;
    private final ObjectMapper mapper;
    private UUID sector;
    private int problemPosition;

    @Autowired
    LeaderboardControllerTest(WebApplicationContext context, JdbcTemplate db, ObjectMapper mapper) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        this.db = db;
        this.mapper = mapper;
    }

    @BeforeEach
    void createSector() {
        UUID stage = id("INSERT INTO stages (language_id, name, position) SELECT id, 'Stage', 1 FROM languages "
            + "WHERE code = 'PYTHON' RETURNING id");
        sector = id("INSERT INTO sectors (stage_id, name, position) VALUES (?, 'Sector', 1) RETURNING id", stage);
    }

    // Keep the database profile read and replace only its clock for repeatable HTTP requests.
    private void at(Instant now) {
        doAnswer(call -> {
            var profile = (GamificationRepository.Learner) call.callRealMethod();
            return new GamificationRepository.Learner(profile.id(), profile.xp(), profile.timeZone(),
                profile.blocked(), now);
        }).when(repository).learner(any(UUID.class));
    }

    @ParameterizedTest
    @CsvSource({
        "week,WEEK,2026-03-28T15:00:00Z,2026-03-22T22:00:00Z,2026-03-29T21:00:00Z,167",
        "week,WEEK,2026-10-25T13:00:00Z,2026-10-18T21:00:00Z,2026-10-25T22:00:00Z,169",
        "week,WEEK,2027-01-01T10:00:00Z,2026-12-27T22:00:00Z,2027-01-03T22:00:00Z,168",
        "month,MONTH,2026-12-31T22:00:00Z,2026-12-31T22:00:00Z,2027-01-31T22:00:00Z,744",
        "year,YEAR,2026-12-31T21:59:59Z,2025-12-31T22:00:00Z,2026-12-31T22:00:00Z,8760"
    })
    void countsOnlyAwardsWithinCalendarPeriod(String query, String period, Instant now, Instant start,
                                               Instant end, long hours) throws Exception {
        at(now);
        UUID viewer = user(1, "Pilot", BUCHAREST);
        award(viewer, 1, start.minus(1, ChronoUnit.MICROS));
        award(viewer, 2, start);
        award(viewer, 4, end.minus(1, ChronoUnit.MICROS));
        award(viewer, 8, end);

        var result = json(viewer, BOARD + "?period=" + query);
        assertThat(result.get("period").asString()).isEqualTo(period);
        assertThat(result.get("timeZone").asString()).isEqualTo(BUCHAREST);
        assertThat(result.get("startsAt").asString()).isEqualTo(start.toString());
        assertThat(result.get("resetsAt").asString()).isEqualTo(end.toString());
        assertThat(ChronoUnit.HOURS.between(start, end)).isEqualTo(hours);
        assertThat(result.at("/me/periodXp").asInt()).isEqualTo(6);
    }

    @Test
    void comparesEveryoneInViewersWeekAndReadsStreakInParticipantsZone() throws Exception {
        at(NOW);
        UUID east = user(1, "East", BUCHAREST);
        UUID west = user(2, "West", "America/Los_Angeles");
        award(east, 10, Instant.parse("2026-03-29T21:15:00Z"));
        award(west, 40, Instant.parse("2026-03-29T20:59:00Z"));
        db.update("INSERT INTO user_streaks (user_id, current_streak, longest_streak, last_active_day) "
            + "VALUES (?, 4, 4, DATE '2026-03-28')", west);

        var eastern = json(east, BOARD);
        assertThat(eastern).isEqualTo(json(east, BOARD + "?period=week"));
        assertThat(eastern.at("/startsAt").asString()).isEqualTo("2026-03-29T21:00:00Z");
        assertThat(eastern.at("/top/0/displayName").asString()).isEqualTo("East");
        assertThat(eastern.at("/top/0/periodXp").asInt()).isEqualTo(10);
        assertThat(eastern.at("/top/1/displayName").asString()).isEqualTo("West");
        assertThat(eastern.at("/top/1/periodXp").asInt()).isZero();
        assertThat(eastern.at("/top/1/currentStreak").asInt()).isEqualTo(4);

        var western = json(west, BOARD);
        assertThat(western.at("/startsAt").asString()).isEqualTo("2026-03-23T07:00:00Z");
        assertThat(western.at("/top/0/displayName").asString()).isEqualTo("West");
        assertThat(western.at("/top/0/periodXp").asInt()).isEqualTo(40);
        assertThat(western.at("/top/1/displayName").asString()).isEqualTo("East");
        assertThat(western.at("/top/1/periodXp").asInt()).isEqualTo(10);
    }

    @Test
    void ordersAllActiveUsersBeforeTakingTopTenAndUsesPostgresUuidOrderForGap() throws Exception {
        at(NOW);
        for (int i = 1; i <= 9; i++) {
            award(user(i, "Pilot " + i, "UTC"), 60, NOW);
        }
        UUID cutoff = createUser(UUID.fromString("80000000-0000-7000-8000-000000000000"), "Cutoff", "UTC");
        UUID earlier = user(10, "Earlier", "UTC");
        UUID later = createUser(UUID.fromString("ffffffff-0000-7000-8000-000000000000"), "Later", "UTC");
        award(cutoff, 50, NOW);
        award(earlier, 30, NOW);
        award(later, 30, NOW);
        UUID newcomer = user(11, "Newcomer", "UTC");
        UUID blocked = user(20, "Blocked", "UTC");
        award(blocked, 100, NOW);
        block(blocked);

        var inside = json(cutoff, BOARD);
        var top = inside.get("top");
        assertThat(top.size()).isEqualTo(10);
        for (int i = 0; i < 9; i++) {
            assertThat(top.get(i).get("position").asInt()).isEqualTo(i + 1);
            assertThat(top.get(i).get("displayName").asString()).isEqualTo("Pilot " + (i + 1));
        }
        assertThat(top.get(9)).isEqualTo(inside.get("me"));
        assertThat(inside.at("/me/position").asInt()).isEqualTo(10);
        assertThat(inside.at("/xpToTop10").asInt()).isZero();
        var winsTie = json(earlier, BOARD);
        assertThat(winsTie.get("top")).isEqualTo(top);
        assertThat(winsTie.at("/me/position").asInt()).isEqualTo(11);
        assertThat(winsTie.at("/xpToTop10").asInt()).isEqualTo(20);
        var losesTie = json(later, BOARD);
        assertThat(losesTie.get("top")).isEqualTo(top);
        assertThat(losesTie.at("/me/position").asInt()).isEqualTo(12);
        assertThat(losesTie.at("/xpToTop10").asInt()).isEqualTo(21);
        var unscored = json(newcomer, BOARD);
        assertThat(unscored.at("/me/displayName").asString()).isEqualTo("Newcomer");
        assertThat(unscored.at("/me/position").asInt()).isEqualTo(13);
        assertThat(unscored.at("/me/periodXp").asInt()).isZero();

        award(earlier, 20, NOW);
        var tied = json(earlier, BOARD);
        assertThat(tied.at("/me/position").asInt()).isEqualTo(10);
        assertThat(tied.at("/top/9")).isEqualTo(tied.get("me"));
        assertThat(json(cutoff, BOARD).at("/me/position").asInt()).isEqualTo(11);
    }

    @Test
    void includesActiveAdminsAndZeroScoresAndUsesLiveProgressRank() throws Exception {
        at(NOW);
        UUID viewer = user(1, "Profile name", "UTC");
        UUID admin = user(2, "Administrator", "UTC");
        db.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin);
        award(admin, 0, NOW);
        db.update("UPDATE users SET xp = 35 WHERE id = ?", viewer);
        var initial = json(viewer, BOARD);
        assertThat(initial.get("top").size()).isEqualTo(2);
        assertThat(initial.at("/me/displayName").asString()).isEqualTo("Profile name");
        assertThat(initial.at("/me/periodXp").asInt()).isZero();
        assertThat(initial.at("/me/rank").asString()).isEqualTo("PILOT");
        assertThat(initial.at("/top/1/displayName").asString()).isEqualTo("Administrator");
        assertThat(initial.at("/top/1/periodXp").asInt()).isZero();

        db.update("UPDATE app_settings SET value = '40' WHERE key = 'pilotTotalXp'");
        var updated = json(viewer, BOARD);
        assertThat(updated.at("/me/rank").asString()).isEqualTo("CADET");
        assertThat(updated.at("/me/rank")).isEqualTo(json(viewer, "/api/v1/me/progress").get("rank"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "WEEK", "all"})
    void rejectsInvalidPeriod(String value) throws Exception {
        UUID viewer = user(1, "Active", "UTC");
        request(viewer, BOARD + "?period=" + value).andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/bad-request"))
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void requiresAnAuthenticatedActiveViewer() throws Exception {
        mvc.perform(get(BOARD)).andExpect(status().isUnauthorized());
        UUID viewer = user(1, "Blocked", "UTC");
        block(viewer);
        request(viewer, BOARD).andExpect(status().isForbidden());
    }

    private UUID user(int suffix, String name, String zone) {
        return createUser(new UUID(0, suffix), name, zone);
    }

    private UUID createUser(UUID userId, String name, String zone) {
        db.update("INSERT INTO users (id, auth_subject, email, display_name, time_zone) VALUES (?, ?, ?, ?, ?)",
            userId, userId.toString(), userId + "@example.test", name, zone);
        return userId;
    }

    private void block(UUID userId) {
        db.update("UPDATE users SET status = 'BLOCKED', blocked_reason = 'test', blocked_by = id, "
            + "blocked_at = now() WHERE id = ?", userId);
    }

    private void award(UUID userId, int xp, Instant when) {
        UUID problem = id("INSERT INTO problems (sector_id, position) VALUES (?, ?) RETURNING id",
            sector, ++problemPosition);
        UUID revision = id("INSERT INTO problem_revisions (problem_id, revision_number) VALUES (?, 1) RETURNING id",
            problem);
        var timestamp = Timestamp.from(when);
        UUID submission = id("INSERT INTO submissions (user_id, problem_id, problem_revision_id, language, code, "
            + "status, tests_total, tests_passed, submitted_at, finished_at) "
            + "VALUES (?, ?, ?, 'PYTHON', 'pass', 'ACCEPTED', 1, 1, ?, ?) RETURNING id",
            userId, problem, revision, timestamp, timestamp);
        db.update("INSERT INTO xp_events (user_id, problem_id, submission_id, base_xp, hints_used, "
            + "xp_awarded, awarded_at) VALUES (?, ?, ?, 100, 0, ?, ?)", userId, problem, submission, xp, timestamp);
        db.update("UPDATE users SET xp = xp + ? WHERE id = ?", xp, userId);
    }

    private UUID id(String sql, Object... args) {
        return db.queryForObject(sql, UUID.class, args);
    }

    private ResultActions request(UUID viewer, String path) throws Exception {
        return mvc.perform(get(path).with(jwt().jwt(token -> token.subject(viewer.toString())
            .claim("name", "Token name").claim("email", viewer + "@example.test"))));
    }

    private JsonNode json(UUID viewer, String path) throws Exception {
        var result = request(viewer, path).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsByteArray());
    }
}
