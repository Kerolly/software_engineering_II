package com.ttvz.kodeling.submissions.dto;

import com.ttvz.kodeling.submissions.SubmissionStatus;
import java.util.UUID;

public record CreateSubmissionResponse(UUID id, SubmissionStatus status) {
}
