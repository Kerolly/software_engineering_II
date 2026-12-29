package com.ttvz.kodeling.problems;

import com.ttvz.kodeling.auth.UserPrincipal;
import com.ttvz.kodeling.problems.dto.HintResponse;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/problems/{slug}/hints")
@Tag(name = "problems")
@SecurityRequirement(name = "bearerAuth")
public class HintController {
    private final ProblemService service;

    HintController(ProblemService service) {
        this.service = service;
    }

    @PostMapping(value = "/{position}/reveal", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "revealHint", summary = "Reveal a hint; it lowers the XP of an unsolved problem")
    @ApiResponse(responseCode = "200", description = "The hint", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Authentication required",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Problem locked or account access restricted",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "No such problem or hint",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "An earlier hint is not revealed yet",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public HintResponse revealHint(@Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal,
                                   @PathVariable String slug, @PathVariable int position) {
        return service.revealHint(principal.id(), slug, position);
    }
}
