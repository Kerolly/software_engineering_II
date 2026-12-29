package com.ttvz.kodeling.submissions;

import com.ttvz.kodeling.problems.dto.ProblemResponse.TestCase;
import java.util.List;
import java.util.UUID;

/** Runs the code against the tests (docs/design/grader.md, section 2). */
interface Grader {
    /** Throws {@link GraderException} when there is no usable verdict. */
    Verdict grade(UUID requestId, String code, List<TestCase> tests);

    record Verdict(String requestId, Outcome outcome, Error compileError, List<Result> tests) {
    }

    record Result(int index, TestStatus status, Object actualOutput, String stdout, Error error, int runtimeMs) {
    }

    record Error(String type, String message, Integer line) {
    }

    enum Outcome {
        COMPLETED,
        COMPILE_ERROR
    }

    class GraderException extends RuntimeException {
        GraderException(String message) {
            super(message);
        }

        GraderException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
