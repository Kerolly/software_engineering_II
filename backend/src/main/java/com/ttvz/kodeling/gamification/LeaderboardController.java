package com.ttvz.kodeling.gamification;

import com.ttvz.kodeling.auth.UserPrincipal;
import com.ttvz.kodeling.gamification.dto.LeaderboardResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "leaderboard")
@SecurityRequirement(name = "bearerAuth")
public class LeaderboardController {
    private final LeaderboardService service;

    LeaderboardController(LeaderboardService service) {
        this.service = service;
    }

    @GetMapping(value = "/leaderboard", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getLeaderboard", summary = "Get the top ten and your position by XP earned this period")
    @ApiResponse(responseCode = "200", description = "Leaderboard in your time zone", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid period",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Account access is restricted",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public LeaderboardResponse getLeaderboard(
        @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal,
        @Parameter(schema = @Schema(allowableValues = {"week", "month", "year"}, defaultValue = "week"))
        @RequestParam(required = false) String period
    ) {
        return service.leaderboard(principal.id(), LeaderboardPeriod.parse(period));
    }
}
