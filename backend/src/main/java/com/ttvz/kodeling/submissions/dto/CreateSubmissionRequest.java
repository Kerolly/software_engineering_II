package com.ttvz.kodeling.submissions.dto;

import jakarta.validation.constraints.NotBlank;

/** Source code only: a verdict is never taken from the client. */
public record CreateSubmissionRequest(@NotBlank String problemSlug, @NotBlank String language,
                                      @NotBlank String code) {
}
