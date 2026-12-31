package com.ttvz.kodeling.problems.admin;

import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.problems.ProblemDifficulty;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.ProblemDraftFields;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.json.JsonMapper;

@JsonDeserialize(using = DraftChanges.Reader.class)
@Schema(implementation = ProblemDraftFields.class)
record DraftChanges(JsonNode fields) {
    private static final Set<String> ALLOWED = Set.of("title", "slug", "stageId", "sectorId", "position",
        "difficulty", "statementMarkdown", "parameterSignature", "starterCode", "referenceSolution",
        "testCases", "hints", "tags");

    // Retain omitted vs explicit null fields and exact decimal values in arbitrary JSON test data.
    static final ObjectReader JSON = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
        .build().readerFor(JsonNode.class);

    static class Reader extends ValueDeserializer<DraftChanges> {
        @Override
        public DraftChanges deserialize(JsonParser parser, DeserializationContext context) {
            return new DraftChanges(JSON.with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(parser));
        }
    }

    DraftChanges {
        if (!fields.isObject() || fields.isEmpty() || !ALLOWED.containsAll(fields.propertyNames())) {
            throw invalid("Expected a non-empty object with supported editor fields");
        }
        for (String field : Set.of("title", "slug", "statementMarkdown", "parameterSignature", "starterCode",
            "referenceSolution")) {
            validateText(fields.get(field), field);
        }
        if (fields.hasNonNull("slug") && !fields.get("slug").stringValue().matches("[a-z0-9]+(-[a-z0-9]+)*")) {
            throw invalid("slug must be lowercase kebab-case");
        }
        for (String key : Set.of("stageId", "sectorId")) {
            if (fields.has(key)) {
                uuid(fields.get(key), key);
            }
        }
        if (fields.has("position")) {
            JsonNode position = fields.get("position");
            if (!position.isIntegralNumber() || !position.canConvertToInt() || position.intValue() <= 0) {
                throw invalid("position must be a positive integer");
            }
        }
        if (fields.has("difficulty")) {
            try {
                ProblemDifficulty.valueOf(fields.get("difficulty").asString(""));
            } catch (IllegalArgumentException ex) {
                throw invalid("Invalid difficulty");
            }
        }
        for (String key : Set.of("testCases", "hints", "tags")) {
            if (fields.has(key) && !fields.get(key).isArray()) {
                throw invalid(key + " must be an array");
            }
        }
        for (JsonNode test : fields.path("testCases")) {
            if (!test.isObject() || !Set.of("args", "expected", "description").containsAll(test.propertyNames())
                || (test.hasNonNull("args") && !test.get("args").isArray())) {
                throw invalid("Each test needs an object with optional args (array), expected and description");
            }
            validateNumbers(test.path("args"));
            validateNumbers(test.path("expected"));
            validateText(test.get("description"), "description");
        }
        if (fields.path("hints").size() > 3) {
            throw invalid("At most three hints are supported");
        }
        for (JsonNode hint : fields.path("hints")) {
            validateText(hint, "hint");
        }
        Set<String> tags = new HashSet<>();
        for (JsonNode tag : fields.path("tags")) {
            validateText(tag, "tag");
            if (tag.isString() && tag.stringValue().codePointCount(0, tag.stringValue().length()) > 64) {
                throw invalid("Tags may have at most 64 characters");
            }
            if (!tag.isString() || tag.stringValue().isBlank() || !tags.add(tag.stringValue())) {
                throw invalid("Tags must be distinct non-blank strings");
            }
        }
    }

    private static void validateNumbers(JsonNode value) {
        if (value.isNumber()) {
            var number = value.decimalValue();
            long scale = number.scale();
            long integerDigits = Math.max(1L, number.precision() - scale);
            if (integerDigits + Math.max(0L, scale) > 400) {
                throw invalid("Test numbers may have at most 400 decimal digits");
            }
        }
        for (JsonNode child : value) {
            validateNumbers(child);
        }
    }

    UUID uuid(String key) {
        return uuid(fields.get(key), key);
    }

    private static UUID uuid(JsonNode node, String key) {
        try {
            String value = node.asString("");
            UUID result = UUID.fromString(value);
            if (result.toString().equalsIgnoreCase(value)) {
                return result;
            }
        } catch (IllegalArgumentException ignored) {
            // Report the editor field to the client.
        }
        throw invalid("Invalid " + key);
    }

    private static void validateText(JsonNode node, String key) {
        if (node != null && !node.isNull() && (!node.isString() || node.stringValue().indexOf('\0') >= 0)) {
            throw invalid("Invalid text for " + key);
        }
    }

    private static BadRequestException invalid(String detail) {
        return new BadRequestException(detail);
    }
}
