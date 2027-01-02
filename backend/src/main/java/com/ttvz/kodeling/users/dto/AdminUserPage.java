package com.ttvz.kodeling.users.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(requiredProperties = {"items", "page", "size", "totalItems", "totalPages"})
public record AdminUserPage(List<AdminUser> items, int page, int size, long totalItems, long totalPages) {
}
