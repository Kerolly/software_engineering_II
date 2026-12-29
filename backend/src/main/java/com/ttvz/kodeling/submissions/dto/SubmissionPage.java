package com.ttvz.kodeling.submissions.dto;

import com.ttvz.kodeling.submissions.SubmissionStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SubmissionPage(List<SubmissionSummary> items, int page, int size, long totalItems, long totalPages) {
    public record SubmissionSummary(UUID id, String language, SubmissionStatus status, int testsTotal, int testsPassed,
                          Instant submittedAt) {
    }
}
