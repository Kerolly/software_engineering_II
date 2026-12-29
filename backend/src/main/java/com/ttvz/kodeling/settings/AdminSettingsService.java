package com.ttvz.kodeling.settings;

import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.common.exception.ResourceNotFoundException;
import com.ttvz.kodeling.settings.dto.AdminSettingsResponse;
import com.ttvz.kodeling.settings.dto.SettingsPatch.BadgeUpdate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminSettingsService {
    private final SettingsReader reader;
    private final JdbcClient jdbc;

    public AdminSettingsService(SettingsReader reader, JdbcClient jdbc) {
        this.reader = reader;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminSettingsResponse list() {
        return new AdminSettingsResponse(reader.settings(List.of(IntegerSetting.values()), false), reader.badges());
    }

    @Transactional
    public void updateSetting(String key, int value, UUID editor) {
        IntegerSetting setting = IntegerSetting.fromKey(key)
            .orElseThrow(() -> new ResourceNotFoundException("Setting", key));
        boolean isRank = setting.group() == IntegerSetting.Group.RANKS;
        // Lock the six ranks in a common order before validating neighbouring thresholds.
        var current = reader.settings(isRank ? IntegerSetting.RANKS : List.of(setting), true).stream()
            .collect(Collectors.toMap(AdminSettingsResponse.Setting::key, Function.identity()));
        var row = current.get(key);
        if ((row.minValue() != null && value < row.minValue()) || (row.maxValue() != null && value > row.maxValue())) {
            throw new BadRequestException("Value outside the allowed range for " + key);
        }
        if (isRank) {
            validateRanks(current, setting, value);
        }
        if (value != row.value()) {
            jdbc.sql("UPDATE app_settings SET value = :value, updated_by = :editor WHERE key = :key")
                .param("value", Integer.toString(value)).param("editor", editor).param("key", key).update();
        }
    }

    private static void validateRanks(Map<String, AdminSettingsResponse.Setting> rows, IntegerSetting changed,
                                      int value) {
        Integer previous = null;
        for (IntegerSetting rank : IntegerSetting.RANKS) {
            int threshold = rank == changed ? value : rows.get(rank.key()).value();
            if (previous != null && threshold <= previous) {
                throw new BadRequestException("Rank thresholds must be strictly increasing from Cadet to Commander");
            }
            previous = threshold;
        }
    }

    @Transactional
    public void updateBadge(String code, BadgeUpdate update, UUID editor) {
        if (update.threshold() != null && update.threshold() < 1) {
            throw new BadRequestException("Badge threshold must be at least 1");
        }
        var current = reader.badge(code, true).orElseThrow(() -> new ResourceNotFoundException("Badge", code));
        int threshold = update.threshold() == null ? current.threshold() : update.threshold();
        boolean enabled = update.enabled() == null ? current.enabled() : update.enabled();
        if (threshold != current.threshold() || enabled != current.enabled()) {
            jdbc.sql("UPDATE badges SET threshold = :threshold, enabled = :enabled, updated_by = :editor "
                    + "WHERE code = :code")
                .param("threshold", threshold).param("enabled", enabled).param("editor", editor)
                .param("code", code).update();
        }
    }
}
