package com.ttvz.kodeling.settings;

import com.ttvz.kodeling.settings.dto.AdminSettingsResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class SettingsReader {

    private final JdbcClient jdbc;

    public SettingsReader(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public int getInt(IntegerSetting setting) {
        return jdbc.sql("SELECT value, value_type FROM app_settings WHERE key = :key")
            .param("key", setting.key())
            .query((row, index) -> integerValue(row, setting.key()))
            .optional()
            .orElseThrow(() -> new IllegalStateException("Missing setting " + setting.key()));
    }

    /** One snapshot, ordered from Cadet through Commander. */
    public List<Integer> rankThresholds() {
        var values = settings(IntegerSetting.RANKS, false).stream().collect(Collectors.toMap(
            AdminSettingsResponse.Setting::key, AdminSettingsResponse.Setting::value));
        return IntegerSetting.RANKS.stream().map(rank -> values.get(rank.key())).toList();
    }

    private static int integerValue(ResultSet row, String key) throws SQLException {
        if (!"INTEGER".equals(row.getString("value_type"))) {
            throw new IllegalStateException("Expected INTEGER type for setting " + key);
        }
        try {
            return Integer.parseInt(row.getString("value"));
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("Invalid integer value for setting " + key, ex);
        }
    }

    public BadgeSettings getBadge(String code) {
        return badge(code, false).orElseThrow(() -> new IllegalStateException("Missing badge " + code));
    }

    Optional<BadgeSettings> badge(String code, boolean lockForUpdate) {
        String sql = "SELECT threshold, enabled FROM badges WHERE code = :code";
        return jdbc.sql(sql + (lockForUpdate ? " FOR UPDATE" : ""))
            .param("code", code)
            .query((row, index) -> new BadgeSettings(row.getInt("threshold"), row.getBoolean("enabled")))
            .optional();
    }

    List<AdminSettingsResponse.Setting> settings(Collection<IntegerSetting> keys, boolean lockForUpdate) {
        var rows = jdbc.sql("""
            SELECT key, value, value_type, CAST(min_value AS integer) AS minimum,
                   CAST(max_value AS integer) AS maximum, updated_by, updated_at
            FROM app_settings WHERE key IN (:keys) ORDER BY key
            """ + (lockForUpdate ? " FOR UPDATE" : ""))
            .param("keys", keys.stream().map(IntegerSetting::key).toList())
            .query((row, index) -> {
                String key = row.getString("key");
                return new AdminSettingsResponse.Setting(key, IntegerSetting.fromKey(key).orElseThrow().group(),
                    integerValue(row, key), row.getObject("minimum", Integer.class),
                    row.getObject("maximum", Integer.class), row.getObject("updated_by", UUID.class),
                    row.getTimestamp("updated_at").toInstant());
            }).list();
        if (rows.size() != keys.size()) {
            throw new IllegalStateException("Missing seeded settings");
        }
        return rows;
    }

    List<AdminSettingsResponse.Badge> badges() {
        return jdbc.sql("""
            SELECT code, name, description, rule_type, threshold, enabled, updated_by, updated_at
            FROM badges ORDER BY code
            """).query((row, index) -> new AdminSettingsResponse.Badge(row.getString("code"), row.getString("name"),
                row.getString("description"), row.getString("rule_type"), row.getInt("threshold"),
                row.getBoolean("enabled"), row.getObject("updated_by", UUID.class),
                row.getTimestamp("updated_at").toInstant())).list();
    }

    public record BadgeSettings(int threshold, boolean enabled) {
    }
}
