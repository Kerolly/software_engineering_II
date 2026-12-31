package com.ttvz.kodeling.users.dto;

import com.ttvz.kodeling.users.UserRole;
import com.ttvz.kodeling.users.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(requiredProperties = {"id", "displayName", "email", "emailVerified", "role", "status", "level", "xp",
    "currentStreak", "solvedCount"})
public record AdminUser(UUID id, String displayName, String email, boolean emailVerified, UserRole role,
                        UserStatus status, int level, int xp, int currentStreak, long solvedCount) {
}
