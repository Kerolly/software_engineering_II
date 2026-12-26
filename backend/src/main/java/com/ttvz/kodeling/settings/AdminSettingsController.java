package com.ttvz.kodeling.settings;

import com.ttvz.kodeling.auth.UserPrincipal;
import com.ttvz.kodeling.settings.dto.AdminSettingsResponse;
import com.ttvz.kodeling.settings.dto.SettingsPatch.BadgeUpdate;
import com.ttvz.kodeling.settings.dto.SettingsPatch.SettingUpdate;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/settings")
@Tag(name = "admin-settings")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Missing, invalid or revoked authentication",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "403", description = "Administrator access required or account restricted",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
public class AdminSettingsController {
    private final AdminSettingsService service;

    public AdminSettingsController(AdminSettingsService service) {
        this.service = service;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listAdminSettings", summary = "List game settings and badge rules with their last editor")
    @ApiResponse(responseCode = "200", description = "Current configuration", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Missing identity profile data",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public AdminSettingsResponse list() {
        return service.list();
    }

    @PatchMapping(path = "/{key}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "updateAdminSetting", summary = "Change one integer setting")
    @ApiResponse(responseCode = "204", description = "Setting saved", content = @Content)
    @ApiResponse(responseCode = "400", description = "Invalid value, range or rank order",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Unknown setting key",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public void updateSetting(@PathVariable String key, @RequestBody SettingUpdate request,
                              @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal) {
        service.updateSetting(key, request.value(), principal.id());
    }

    @PatchMapping(path = "/badges/{code}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "updateAdminBadge", summary = "Change a badge threshold, its activation, or both")
    @ApiResponse(responseCode = "204", description = "Badge saved", content = @Content)
    @ApiResponse(responseCode = "400", description = "Invalid badge update",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Unknown badge code",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public void updateBadge(@PathVariable String code, @RequestBody BadgeUpdate request,
                            @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal) {
        service.updateBadge(code, request, principal.id());
    }
}
