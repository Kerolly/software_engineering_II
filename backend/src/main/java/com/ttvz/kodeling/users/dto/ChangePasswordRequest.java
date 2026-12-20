package com.ttvz.kodeling.users.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
    @NotBlank
    @Size(min = 12, max = 128)
    @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
    String newPassword
) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[newPassword=REDACTED]";
    }
}
