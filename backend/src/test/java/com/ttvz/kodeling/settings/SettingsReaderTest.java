package com.ttvz.kodeling.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@DirtiesContext
class SettingsReaderTest {
    // Committed edits must stay isolated from the application's settings and other test runs.
    private static final String SCHEMA = "settings_test_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void useTestSchema(DynamicPropertyRegistry properties) {
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.datasource.hikari.data-source-properties.currentSchema", () -> SCHEMA);
    }

    @AfterAll
    static void removeTestSchema(@Autowired JdbcClient jdbc) {
        jdbc.sql("DROP SCHEMA " + SCHEMA + " CASCADE").update();
    }

    @Test
    void readsEveryIntegerSettingFromTheSeed(@Autowired SettingsReader settings) {
        for (IntegerSetting setting : IntegerSetting.values()) {
            assertThat(settings.getInt(setting)).as(setting.key()).isNotNegative();
        }
    }

    @Test
    void seesNewValuesOnlyAfterTheWriterCommits(@Autowired SettingsReader settings, @Autowired DataSource dataSource)
        throws SQLException {
        var key = IntegerSetting.EASY_SOLVES_TO_UNLOCK_MEDIUM;
        assertThat(settings.getInt(key)).isEqualTo(10);
        assertThat(settings.getBadge("KD-01")).isEqualTo(new SettingsReader.BadgeSettings(1, true));

        try (var writer = dataSource.getConnection(); var sql = writer.createStatement()) {
            assertThat(writer.getSchema()).isEqualTo(SCHEMA);
            writer.setAutoCommit(false);
            assertThat(sql.executeUpdate("UPDATE app_settings SET value = '8' WHERE key = 'easySolvesToUnlockMedium'"))
                .isOne();
            assertThat(sql.executeUpdate("UPDATE badges SET threshold = 2, enabled = false WHERE code = 'KD-01'"))
                .isOne();
            assertThat(settings.getInt(key)).isEqualTo(10);
            assertThat(settings.getBadge("KD-01")).isEqualTo(new SettingsReader.BadgeSettings(1, true));
            writer.commit();
        }

        assertThat(settings.getInt(key)).isEqualTo(8);
        assertThat(settings.getBadge("KD-01")).isEqualTo(new SettingsReader.BadgeSettings(2, false));
    }

    @Test
    @Transactional
    void rejectsIncorrectTypesAndMalformedValues(@Autowired SettingsReader settings, @Autowired JdbcClient jdbc) {
        var key = IntegerSetting.DAILY_XP_CAP;
        jdbc.sql("UPDATE app_settings SET value_type = 'TEXT' WHERE key = 'dailyXpCap'").update();
        assertThatIllegalStateException().isThrownBy(() -> settings.getInt(key)).withMessageContaining(key.key());

        jdbc.sql("UPDATE app_settings SET value_type = 'INTEGER', value = '2.5' WHERE key = 'dailyXpCap'").update();
        assertThatIllegalStateException().isThrownBy(() -> settings.getInt(key)).withMessageContaining(key.key());
    }
}
