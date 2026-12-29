package com.ttvz.kodeling.problems.admin;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.AdminProblemEditor;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public final class Grading {
    private Grading() {
    }

    public record DryRunInput(@Schema(description = "Omit to check the saved reference solution") String code) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static DryRunInput parse(JsonNode body) {
            if (!body.isObject() || !Set.of("code").containsAll(body.propertyNames())
                || (body.has("code") && !body.get("code").isString())) {
                throw new IllegalArgumentException("Expected an object with an optional code string");
            }
            return new DryRunInput(body.has("code") ? body.get("code").stringValue() : null);
        }
    }

    record Snapshot(AdminProblemEditor editor, String language, String version, List<Integer> positions) {
    }

    record GradeTest(int index, List<Object> args, Object expected) {
    }

    record GradeRequest(UUID requestId, String language, String entryPoint, String code, List<GradeTest> tests) {
    }

    public enum GradeOutcome { COMPLETED, COMPILE_ERROR }

    public enum TestStatus { PASSED, WRONG_ANSWER, RUNTIME_ERROR, TIME_LIMIT_EXCEEDED, NOT_EXECUTED }

    public record GradeError(String type, String message, Integer line) {
    }

    public record GraderRuntime(String deno, String pyodide, String python) {
    }

    public record GradeTestResult(int index, TestStatus status,
                                  @Schema(types = {"object", "array", "string", "number", "boolean", "null"})
                                  Object actualOutput, String stdout, GradeError error, long runtimeMs) {
    }

    public record GradeReport(UUID requestId, GradeOutcome outcome, GradeError compileError,
                              List<GradeTestResult> tests,
                              GraderRuntime runtime) {
    }
}
