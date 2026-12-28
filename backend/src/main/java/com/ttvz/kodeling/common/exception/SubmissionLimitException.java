package com.ttvz.kodeling.common.exception;

import org.springframework.http.HttpStatus;

/** A submission refused for now: {@code 429} for the user's own limits, {@code 503} for the global one. */
public class SubmissionLimitException extends RuntimeException {
    private final HttpStatus status;
    private final long retryAfterSeconds;

    public SubmissionLimitException(HttpStatus status, long retryAfterSeconds, String message) {
        super(message);
        this.status = status;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
