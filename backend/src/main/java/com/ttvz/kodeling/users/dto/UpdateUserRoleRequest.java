package com.ttvz.kodeling.users.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.ttvz.kodeling.users.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.JsonNode;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {"role"})
public record UpdateUserRoleRequest(UserRole role) {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static UpdateUserRoleRequest fromJson(JsonNode body) {
        JsonNode role = body.path("role");
        if (!body.isObject() || body.size() != 1 || !role.isString()) {
            throw new IllegalArgumentException("Expected an object with a role of USER or ADMIN");
        }
        return new UpdateUserRoleRequest(UserRole.valueOf(role.stringValue()));
    }
}
