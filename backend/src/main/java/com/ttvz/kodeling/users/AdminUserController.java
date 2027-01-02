package com.ttvz.kodeling.users;

import com.ttvz.kodeling.auth.UserPrincipal;
import com.ttvz.kodeling.users.dto.AdminUser;
import com.ttvz.kodeling.users.dto.AdminUserPage;
import com.ttvz.kodeling.users.dto.BlockUserRequest;
import com.ttvz.kodeling.users.dto.UpdateUserRoleRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/admin/users", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "admin-users")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "400", description = "Invalid parameter or identity profile",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "401", description = "Authentication required",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "403", description = "Administrator access required or account restricted",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
public class AdminUserController {
    private final AdminUserReadRepository users;
    private final AdminUserStatusService statuses;

    AdminUserController(AdminUserReadRepository users, AdminUserStatusService statuses) {
        this.users = users;
        this.statuses = statuses;
    }

    @GetMapping
    @Operation(operationId = "listAdminUsers", summary = "List users ordered by name and local ID")
    @ApiResponse(responseCode = "200", description = "Page of matching users", useReturnTypeSchema = true)
    public AdminUserPage list(
        @Parameter(description = "Case-insensitive literal substring of the display name or email")
        @RequestParam(defaultValue = "") String search,
        @RequestParam(required = false) UserStatus status,
        @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
        @RequestParam(defaultValue = "0") int page,
        @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100",
            defaultValue = "20"))
        @RequestParam(defaultValue = "20") int size
    ) {
        return users.list(search, status, page, size);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getAdminUser", summary = "Get a user and their current progress by local ID")
    @ApiResponse(responseCode = "200", description = "User profile and progress", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Unknown user",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public AdminUser get(@PathVariable UUID id) {
        return users.get(id);
    }

    @PostMapping(path = "/{id}/block", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "blockUser", summary = "Block a user with an optional reason")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "204", description = "User is blocked", content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown user", content = @Content(
        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Self-block, bootstrap or last active administrator",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public void block(@PathVariable UUID id, @RequestBody(required = false) BlockUserRequest body,
                      @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        statuses.block(actor.id(), id, body == null ? null : body.reason());
    }

    @PostMapping("/{id}/unblock")
    @Operation(operationId = "unblockUser", summary = "Unblock a user and clear the blocking details")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "204", description = "User is active", content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown user", content = @Content(
        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void unblock(@PathVariable UUID id, @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        statuses.unblock(actor.id(), id);
    }

    @PatchMapping("/{id}/role")
    @Operation(operationId = "updateUserRole", summary = "Set a user's local role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "204", description = "Requested role is set", content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown user", content = @Content(
        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Bootstrap or last active administrator", content = @Content(
        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void updateRole(@PathVariable UUID id, @RequestBody UpdateUserRoleRequest body,
                           @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal actor) {
        statuses.updateRole(actor.id(), id, body.role());
    }
}
