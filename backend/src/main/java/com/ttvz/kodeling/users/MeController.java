package com.ttvz.kodeling.users;

import com.ttvz.kodeling.auth.PasswordService;
import com.ttvz.kodeling.auth.UserAuthenticationToken;
import com.ttvz.kodeling.auth.UserPrincipal;
import com.ttvz.kodeling.users.dto.ChangePasswordRequest;
import com.ttvz.kodeling.users.dto.MeResponse;
import com.ttvz.kodeling.users.dto.UpdateTimeZoneRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me")
@Tag(name = "users")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "400", description = "Invalid request or missing profile data",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "401", description = "Missing, invalid or revoked authentication",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "403", description = "Account access is restricted",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
public class MeController {

    private final UserService userService;
    private final PasswordService passwordService;

    public MeController(
        UserService userService,
        PasswordService passwordService
    ) {
        this.userService = userService;
        this.passwordService = passwordService;
    }

    @GetMapping
    @ApiResponse(responseCode = "200", description = "Current profile", useReturnTypeSchema = true)
    @Operation(operationId = "getMe", summary = "Get current user profile")
    public MeResponse getMe(
        @Parameter(hidden = true)
        @AuthenticationPrincipal UserPrincipal principal
    ) {
        return userService.getMe(principal.id());
    }

    @PatchMapping
    @ApiResponse(responseCode = "200", description = "Updated profile", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Time zone change is on cooldown",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @Operation(
        operationId = "updateTimeZone",
        summary = "Update current user time zone"
    )
    public MeResponse updateTimeZone(
        @Parameter(hidden = true)
        @AuthenticationPrincipal UserPrincipal principal,
        @Valid @RequestBody UpdateTimeZoneRequest request
    ) {
        return userService.updateTimeZone(
            principal.id(),
            request.timeZone()
        );
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "204", description = "Password changed. Sign in again.", content = @Content)
    @ApiResponse(responseCode = "409", description = "Initial password change is not required",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Password change is temporarily unavailable",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @Operation(
        operationId = "changePassword",
        summary = "Change initial administrator password"
    )
    public void changePassword(
        @Parameter(hidden = true)
        UserAuthenticationToken authentication,
        @RequestBody ChangePasswordRequest request
    ) {
        passwordService.changePassword(
            authentication.getPrincipal().id(),
            authentication.getToken(),
            request
        );
    }
}
