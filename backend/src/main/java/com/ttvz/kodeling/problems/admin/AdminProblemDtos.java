package com.ttvz.kodeling.problems.admin;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.ttvz.kodeling.problems.ProblemDifficulty;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

public final class AdminProblemDtos {
    private AdminProblemDtos() {
    }

    public enum ProblemStatus { DRAFT, PUBLISHED, ARCHIVED }

    public enum RevisionStatus { DRAFT, PUBLISHED, SUPERSEDED }

    public record AdminProblemSummary(UUID id, ProblemStatus status, boolean hasDraft, UUID revisionId,
                                      RevisionStatus revisionStatus, String title, String slug, UUID stageId,
                                      UUID sectorId, int position, ProblemDifficulty difficulty) {
    }

    public record AdminProblemPage(List<AdminProblemSummary> items, int page, int size, long totalItems,
                                   long totalPages) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record EditorTestCase(
        List<Object> args,
        @Schema(types = {"object", "array", "string", "number", "boolean", "null"}) Object expected,
        String description) {
    }

    public record AdminProblemEditor(AdminProblemSummary problem, String statementMarkdown, String parameterSignature,
                                     String starterCode, String referenceSolution, List<EditorTestCase> testCases,
                                     List<String> hints, List<String> tags) {
    }

    @Schema(description = "Omitted properties keep their draft values. Arrays replace the entire ordered collection.",
        additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record ProblemDraftFields(
        @Schema(types = {"string", "null"}) String title,
        @Schema(types = {"string", "null"}, pattern = "^[a-z0-9]+(-[a-z0-9]+)*$") String slug,
        UUID stageId, UUID sectorId, @Schema(minimum = "1") Integer position, ProblemDifficulty difficulty,
        @Schema(types = {"string", "null"}) String statementMarkdown,
        @Schema(types = {"string", "null"}) String parameterSignature,
        @Schema(types = {"string", "null"}) String starterCode,
        @Schema(types = {"string", "null"}) String referenceSolution, List<EditorTestCase> testCases,
        @ArraySchema(maxItems = 3, schema = @Schema(types = {"string", "null"})) List<String> hints,
        @ArraySchema(uniqueItems = true, schema = @Schema(maxLength = 64)) List<String> tags) {
    }
}
