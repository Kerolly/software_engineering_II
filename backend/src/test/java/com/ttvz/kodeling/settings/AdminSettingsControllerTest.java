package com.ttvz.kodeling.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ttvz.kodeling.settings.dto.AdminSettingsResponse;
import com.ttvz.kodeling.settings.dto.AdminSettingsResponse.Badge;
import com.ttvz.kodeling.settings.dto.AdminSettingsResponse.Setting;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@DirtiesContext
class AdminSettingsControllerTest {
    private static final String SCHEMA = "admin_settings_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String PATH = "/api/v1/admin/settings";
    private static final String MEDIUM = "/easySolvesToUnlockMedium";
    private static final String BADGE = "/badges/KD-01";

    private final String adminSubject = UUID.randomUUID().toString();
    private UUID adminId;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private SettingsReader reader;

    private final MockMvc mvc;

    @Autowired
    AdminSettingsControllerTest(WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @DynamicPropertySource
    static void useTestSchema(DynamicPropertyRegistry properties) {
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.datasource.hikari.data-source-properties.currentSchema", () -> SCHEMA);
    }

    @AfterAll
    static void removeTestSchema(@Autowired JdbcClient jdbc) {
        jdbc.sql("DROP SCHEMA " + SCHEMA + " CASCADE").update();
    }

    @BeforeEach
    void createAdmin() {
        assertThat(jdbc.sql("SELECT current_schema()").query(String.class).single()).isEqualTo(SCHEMA);
        adminId = jdbc.sql("""
            INSERT INTO users (auth_subject, email, display_name, role)
            VALUES (:subject, 'test@example.test', 'Admin', 'ADMIN') RETURNING id
            """).param("subject", adminSubject).query(UUID.class).single();
    }

    @Test
    void listsSeedAndExposesCommittedChangesWithTheirEditor() throws Exception {
        var seed = list();
        assertThat(seed.settings()).extracting(Setting::key, Setting::value).containsExactlyInAnyOrder(
            tuple("easyXp", 10), tuple("mediumXp", 20), tuple("hardXp", 40), tuple("dailyXpCap", 200),
            tuple("hintXpPenaltyPercent", 25), tuple("maxHintsPerProblem", 3), tuple("cadetTotalXp", 0),
            tuple("pilotTotalXp", 30), tuple("navigatorTotalXp", 80), tuple("engineerTotalXp", 150),
            tuple("captainTotalXp", 250), tuple("commanderTotalXp", 400), tuple("easySolvesToUnlockMedium", 10),
            tuple("mediumSolvesToUnlockHard", 5), tuple("streakFreezeUnlockLevel", 3),
            tuple("previousStageSolvedPercent", 100), tuple("maxCodeSizeBytes", 8192),
            tuple("submissionsPerUserPerMinute", 5));
        assertThat(seed.badges()).extracting(Badge::code, Badge::threshold, Badge::enabled).containsExactly(
            tuple("KD-01", 1, true), tuple("KD-02", 10, true), tuple("KD-03", 7, true), tuple("KD-04", 5, true),
            tuple("KD-05", 1, true), tuple("KD-06", 1, true));
        assertThat(seed.settings()).allMatch(s -> s.updatedBy() == null && s.updatedAt() != null);
        assertThat(seed.badges()).allMatch(b -> b.updatedBy() == null && b.updatedAt() != null);

        update(MEDIUM, "{\"value\":10}").andExpect(status().isNoContent());
        assertThat(list()).isEqualTo(seed);
        update(MEDIUM, "{\"value\":8}").andExpect(status().isNoContent());
        assertThat(reader.getInt(IntegerSetting.EASY_SOLVES_TO_UNLOCK_MEDIUM)).isEqualTo(8);
        var setting = medium(list());
        assertThat(setting.value()).isEqualTo(8);
        assertThat(setting.updatedBy()).isEqualTo(adminId);
        assertThat(setting.updatedAt()).isAfter(medium(seed).updatedAt());

        update(BADGE, "{\"threshold\":2,\"enabled\":false}").andExpect(status().isNoContent());
        var saved = list();
        var badge = saved.badges().getFirst();
        assertThat(badge.threshold()).isEqualTo(2);
        assertThat(badge.enabled()).isFalse();
        assertThat(badge.updatedBy()).isEqualTo(adminId);
        assertThat(badge.updatedAt()).isAfter(seed.badges().getFirst().updatedAt());
        assertThat(reader.getBadge("KD-01")).isEqualTo(new SettingsReader.BadgeSettings(2, false));
        update(BADGE, "{\"enabled\":false}").andExpect(status().isNoContent());
        assertThat(list()).isEqualTo(saved);

        update(BADGE, "{\"threshold\":1}").andExpect(status().isNoContent());
        assertThat(reader.getBadge("KD-01")).isEqualTo(new SettingsReader.BadgeSettings(1, false));
    }

    @Test
    void requiresAnAuthenticatedDatabaseAdmin() throws Exception {
        var before = list();
        var user = token(UUID.randomUUID().toString());
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH).with(user)).andExpect(status().isForbidden());
        for (String path : List.of(MEDIUM, BADGE)) {
            String body = path.equals(MEDIUM) ? "{\"value\":7}" : "{\"enabled\":false}";
            mvc.perform(patch(PATH + path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
            mvc.perform(patch(PATH + path).with(user).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        }
        assertThat(list()).isEqualTo(before);
    }

    @Test
    void rejectsUnknownResourcesAndInvalidEditsWithoutChangingAuditFields() throws Exception {
        var before = list();
        rejected("/unknown", "{\"value\":1}", 404);
        rejected("/badges/KD-99", "{\"enabled\":true}", 404);
        for (String value : List.of("\"8\"", "8.5", "true", "null", "2147483648")) {
            rejected(MEDIUM, "{\"value\":" + value + "}", 400);
        }
        rejected("/maxHintsPerProblem", "{\"value\":4}", 400);
        for (String key : List.of("/easyXp", "/mediumXp", "/hardXp", "/dailyXpCap")) {
            rejected(key, "{\"value\":10001}", 400);
        }
        rejected("/cadetTotalXp", "{\"value\":1}", 400);
        rejected("/maxCodeSizeBytes", "{\"value\":16385}", 400);
        rejected("/submissionsPerUserPerMinute", "{\"value\":11}", 400);
        rejected("/pilotTotalXp", "{\"value\":80}", 400);
        rejected("/navigatorTotalXp", "{\"value\":29}", 400);
        rejected(BADGE, "{\"threshold\":0,\"enabled\":false}", 400);
        rejected(BADGE, "{\"threshold\":2,\"enabled\":\"false\"}", 400);
        rejected(BADGE, "{\"threshold\":null}", 400);
        rejected(BADGE, "{}", 400);
        assertThat(list()).isEqualTo(before);
    }

    @Test
    @Transactional
    void acceptsInclusiveBoundsAndIncreasingRankThresholds() throws Exception {
        update("/hintXpPenaltyPercent", "{\"value\":100}").andExpect(status().isNoContent());
        assertThat(reader.getInt(IntegerSetting.HINT_XP_PENALTY_PERCENT)).isEqualTo(100);
        update("/pilotTotalXp", "{\"value\":79}").andExpect(status().isNoContent());
        assertThat(reader.getInt(IntegerSetting.PILOT_TOTAL_XP)).isEqualTo(79);
    }

    private static RequestPostProcessor token(String subject) {
        return jwt().jwt(jwt -> jwt.subject(subject).claim("email", "test@example.test").claim("name", "Test"));
    }

    private static Setting medium(AdminSettingsResponse response) {
        return response.settings().stream().filter(s -> s.key().equals("easySolvesToUnlockMedium"))
            .findFirst().orElseThrow();
    }

    private AdminSettingsResponse list() throws Exception {
        var response = mvc.perform(get(PATH).with(token(adminSubject))).andExpect(status().isOk())
            .andReturn().getResponse();
        return mapper.readValue(response.getContentAsByteArray(), AdminSettingsResponse.class);
    }

    private ResultActions update(String path, String body) throws Exception {
        return mvc.perform(patch(PATH + path).with(token(adminSubject)).contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    private void rejected(String path, String body, int expectedStatus) throws Exception {
        update(path, body).andExpect(status().is(expectedStatus))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(expectedStatus));
    }
}
