package com.ttvz.kodeling.settings.dto;

import com.ttvz.kodeling.settings.IntegerSetting.Group;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminSettingsResponse(List<Setting> settings, List<Badge> badges) {
    public record Setting(
        String key,
        Group group,
        int value,
        @Schema(types = {"integer", "null"}, format = "int32") Integer minValue,
        @Schema(types = {"integer", "null"}, format = "int32") Integer maxValue,
        @Schema(types = {"string", "null"}, format = "uuid", description = "Null until the first admin edit.")
        UUID updatedBy,
        Instant updatedAt
    ) {
    }

    public record Badge(
        String code,
        String name,
        String description,
        String ruleType,
        int threshold,
        boolean enabled,
        @Schema(types = {"string", "null"}, format = "uuid", description = "Null until the first admin edit.")
        UUID updatedBy,
        Instant updatedAt
    ) {
    }
}
