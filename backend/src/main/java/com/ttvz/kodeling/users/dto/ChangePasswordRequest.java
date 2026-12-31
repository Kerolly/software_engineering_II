package com.ttvz.kodeling.users.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
    @NotBlank
    // The minimum with the Auth emulator. PasswordService asks for more in production.
    @Size(min = 6, max = 128)
    @Schema(accessMode = Schema.AccessMode.WRITE_ONLY, format = "password")
    String newPassword
) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[newPassword=REDACTED]";
    }
}
