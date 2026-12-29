package com.ttvz.kodeling.settings.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Set;
import tools.jackson.databind.JsonNode;

public final class SettingsPatch {
    private SettingsPatch() {
    }

    @Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record SettingUpdate(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) int value) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public static SettingUpdate fromJson(JsonNode body) {
            requireFields(body, Set.of("value"));
            return new SettingUpdate(integer(body.get("value"), "value"));
        }
    }

    @Schema(description = "Supply threshold, enabled, or both. Omitted fields keep their current values.",
        additionalProperties = Schema.AdditionalPropertiesValue.FALSE, minProperties = 1)
    public record BadgeUpdate(@Schema(minimum = "1") Integer threshold, Boolean enabled) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public static BadgeUpdate fromJson(JsonNode body) {
            requireFields(body, Set.of("threshold", "enabled"));
            Integer threshold = body.has("threshold") ? integer(body.get("threshold"), "threshold") : null;
            JsonNode enabled = body.get("enabled");
            if (enabled != null && !enabled.isBoolean()) {
                throw new IllegalArgumentException("enabled must be a boolean");
            }
            return new BadgeUpdate(threshold, enabled == null ? null : enabled.booleanValue());
        }
    }

    private static void requireFields(JsonNode body, Set<String> allowed) {
        if (!body.isObject() || body.isEmpty() || !allowed.containsAll(body.propertyNames())) {
            throw new IllegalArgumentException("Expected an object with editable fields");
        }
    }

    private static int integer(JsonNode node, String field) {
        if (node == null || !node.isIntegralNumber() || !node.canConvertToInt()) {
            throw new IllegalArgumentException(field + " must be a 32-bit integer");
        }
        return node.intValue();
    }
}
