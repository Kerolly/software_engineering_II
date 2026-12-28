package com.ttvz.kodeling.submissions.dto;

import com.ttvz.kodeling.submissions.SubmissionStatus;
import com.ttvz.kodeling.submissions.TestStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.ttvz.kodeling.gamification.dto.Reward;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** {@code results} is empty until the status is final, and stays empty for {@code INTERNAL_ERROR}. */
public record SubmissionResponse(
    UUID id, String problemSlug, String language, SubmissionStatus status, String code, Instant submittedAt,
    @Schema(types = {"string", "null"}) Instant finishedAt, SubmissionCounts summary,
    @JsonInclude(JsonInclude.Include.NON_NULL) SubmissionError compileError,
    List<SubmissionTestResult> results, @JsonInclude(JsonInclude.Include.NON_NULL) Reward reward
) {
    public record SubmissionCounts(int total, int passed, int failed) {
    }

    public record SubmissionTestResult(
        int index, TestStatus status, @Schema(types = {"string", "null"}) String description,
        @Schema(types = {"array", "null"}) List<Object> input,
        @Schema(types = {"object", "array", "string", "number", "boolean", "null"}) Object expectedOutput,
        @Schema(types = {"object", "array", "string", "number", "boolean", "null"}) Object actualOutput,
        @Schema(types = {"string", "null"}) String stdout,
            @JsonInclude(JsonInclude.Include.NON_NULL) SubmissionError error,
        @Schema(types = {"integer", "null"}) Integer runtimeMs
    ) {
    }

    public record SubmissionError(String type, @Schema(types = {"string", "null"}) String message,
                        @Schema(types = {"integer", "null"}) Integer line) {
    }
}
