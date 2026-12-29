package com.ttvz.kodeling.gamification;

import com.ttvz.kodeling.auth.UserPrincipal;
import com.ttvz.kodeling.gamification.dto.ProgressResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me/progress")
@Tag(name = "users")
@SecurityRequirement(name = "bearerAuth")
public class ProgressController {
    private final GamificationService service;

    ProgressController(GamificationService service) {
        this.service = service;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getProgress", summary = "Get your XP, rank, streak, badges and daily activity")
    @ApiResponse(responseCode = "200", description = "Current progress", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Authentication required",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Account access is restricted",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public ProgressResponse getProgress(@Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal) {
        return service.progress(principal.id());
    }
}
