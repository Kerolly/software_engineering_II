package com.ttvz.kodeling.users.dto;

import com.ttvz.kodeling.users.UserRole;

import java.time.Instant;
import java.util.UUID;

public record MeResponse(
    UUID id,
    String email,
    String displayName,
    UserRole role,
    String timeZone,
    boolean mustChangePassword,
    int xp,
    int level,
    int currentStreak,
    Instant createdAt
) {
}
