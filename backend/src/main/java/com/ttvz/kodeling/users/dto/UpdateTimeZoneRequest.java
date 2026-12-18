package com.ttvz.kodeling.users.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateTimeZoneRequest(
    @NotBlank String timeZone

) {
}
