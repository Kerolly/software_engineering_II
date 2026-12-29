package com.ttvz.kodeling.curriculum;

import com.fasterxml.jackson.annotation.JsonCreator;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public final class CurriculumDtos {
    private CurriculumDtos() {
    }

    public enum EditableStageStatus { DRAFT, LIVE }

    public enum StageStatus { DRAFT, LIVE, ARCHIVED }

    public record CurriculumTree(List<LanguageBranch> languages) {
    }

    public record LanguageBranch(Language language, List<StageBranch> stages) {
    }

    public record StageBranch(Stage stage, List<Sector> sectors) {
    }

    @Schema(name = "AdminLanguage")
    public record Language(UUID id, String code, String name, int position, boolean enabled,
                           @Schema(types = {"string", "null"}, format = "date-time") OffsetDateTime archivedAt) {
    }

    @Schema(name = "AdminStage")
    public record Stage(UUID id, UUID languageId, String name, int position, StageStatus status) {
    }

    @Schema(name = "AdminSector")
    public record Sector(UUID id, UUID stageId, String name, int position,
                         @Schema(types = {"string", "null"}, format = "date-time") OffsetDateTime archivedAt) {
    }

    public record CreateLanguage(@NotBlank @Schema(maxLength = 32) String code, @NotBlank String name,
                                 @Schema(defaultValue = "false") Boolean enabled) {
        public CreateLanguage {
            if (code != null && code.codePointCount(0, code.length()) > 32) {
                throw new IllegalArgumentException("Language codes may have at most 32 characters");
            }
        }

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static CreateLanguage parse(JsonNode body) {
            fields(body, "code", "name", "enabled");
            return new CreateLanguage(string(body, "code"), string(body, "name"), CurriculumDtos.enabled(body));
        }
    }

    public record CurriculumName(@NotBlank String name) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static CurriculumName parse(JsonNode body) {
            fields(body, "name");
            return new CurriculumName(string(body, "name"));
        }
    }

    public record UpdateLanguage(String name, Boolean enabled) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static UpdateLanguage parse(JsonNode body) {
            fields(body, "name", "enabled");
            return new UpdateLanguage(string(body, "name"), CurriculumDtos.enabled(body));
        }
    }

    public record UpdateStage(String name, EditableStageStatus status) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static UpdateStage parse(JsonNode body) {
            fields(body, "name", "status");
            String status = string(body, "status");
            return new UpdateStage(string(body, "name"), status == null ? null : EditableStageStatus.valueOf(status));
        }
    }

    public record CurriculumOrder(@NotNull @ArraySchema(uniqueItems = true, arraySchema = @Schema(
        description = "All unarchived sibling IDs in the requested order, including disabled or draft members."))
        List<@NotNull UUID> orderedIds) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static CurriculumOrder parse(JsonNode body) {
            fields(body, "orderedIds");
            JsonNode ids = body.path("orderedIds");
            if (!ids.isArray()) {
                throw new IllegalArgumentException("orderedIds must be an array");
            }
            List<UUID> order = ids.values().stream().map(node -> {
                String value = node.asString("");
                UUID id = UUID.fromString(value);
                if (!id.toString().equalsIgnoreCase(value)) {
                    throw new IllegalArgumentException("Invalid UUID");
                }
                return id;
            }).toList();
            if (new HashSet<>(order).size() != order.size()) {
                throw new IllegalArgumentException("Duplicate IDs");
            }
            return new CurriculumOrder(order);
        }
    }

    // Validate the JSON shape locally: omission is meaningful for PATCH, explicit null is invalid.
    private static void fields(JsonNode body, String... allowed) {
        if (!body.isObject() || body.isEmpty() || !Set.of(allowed).containsAll(body.propertyNames())) {
            throw new IllegalArgumentException("Expected a non-empty object with supported fields");
        }
    }

    private static String string(JsonNode body, String key) {
        JsonNode node = body.get(key);
        if (node == null) {
            return null;
        }
        if (!node.isString() || node.stringValue().isBlank() || node.stringValue().indexOf('\0') >= 0) {
            throw new IllegalArgumentException(key + " must be non-blank text without a null character");
        }
        return node.stringValue();
    }

    private static Boolean enabled(JsonNode body) {
        JsonNode node = body.get("enabled");
        if (node == null) {
            return null;
        }
        if (!node.isBoolean()) {
            throw new IllegalArgumentException("enabled must be a boolean");
        }
        return node.booleanValue();
    }
}
