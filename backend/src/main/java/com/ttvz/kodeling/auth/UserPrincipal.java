package com.ttvz.kodeling.auth;

import com.ttvz.kodeling.users.UserRole;
import com.ttvz.kodeling.users.UserStatus;
import com.ttvz.kodeling.users.User;

import java.util.UUID;

public record UserPrincipal(
    UUID id,
    String authSubject,
    UserRole role,
    UserStatus status,
    boolean mustChangePassword
) {

    public static UserPrincipal from(User user) {
        return new UserPrincipal(
            user.getId(),
            user.getAuthSubject(),
            user.getRole(),
            user.getStatus(),
            user.isMustChangePassword()
        );
    }
}
