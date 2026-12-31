package com.ttvz.kodeling.users.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Set;
import tools.jackson.databind.JsonNode;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record BlockUserRequest(@Schema(types = {"string", "null"}, minLength = 1, maxLength = 500,
    description = "Optional reason. A supplied string must contain a non-whitespace character.") String reason) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static BlockUserRequest fromJson(JsonNode body) {
        if (!body.isObject() || !Set.of("reason").containsAll(body.propertyNames())) {
            throw new IllegalArgumentException("Expected an object with an optional reason");
        }
        JsonNode value = body.get("reason");
        if (value == null || value.isNull()) {
            return new BlockUserRequest(null);
        }
        if (!value.isString()) {
            throw new IllegalArgumentException("Expected a text reason");
        }
        String text = value.stringValue();
        if (text.codePointCount(0, text.length()) > 500
            || text.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c) || c == 0x85)
            || text.codePoints().anyMatch(c -> c == 0 || Character.getType(c) == Character.SURROGATE)) {
            throw new IllegalArgumentException("Invalid block reason");
        }
        return new BlockUserRequest(text);
    }
}
