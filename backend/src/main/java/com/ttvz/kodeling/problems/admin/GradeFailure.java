package com.ttvz.kodeling.problems.admin;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/** An editor-facing grading failure. Never include request code or the service credential. */
final class GradeFailure extends RuntimeException {
    final ProblemDetail problem;
    final int retryAfter;

    GradeFailure(HttpStatus status, String type, String detail) {
        this(status, type, detail, 0);
    }

    GradeFailure(HttpStatus status, String type, String detail, int retryAfter) {
        super(detail);
        this.problem = ProblemDetail.forStatusAndDetail(status, detail);
        this.problem.setType(URI.create("https://kodeling/errors/" + type));
        this.retryAfter = retryAfter;
    }

    static GradeFailure unavailable() {
        return new GradeFailure(HttpStatus.SERVICE_UNAVAILABLE, "grader-unavailable", "The grader is unavailable");
    }
}
