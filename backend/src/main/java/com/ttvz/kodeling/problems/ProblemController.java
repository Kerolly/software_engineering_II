package com.ttvz.kodeling.problems;

import com.ttvz.kodeling.auth.UserPrincipal;
import com.ttvz.kodeling.problems.dto.ProblemPage;
import com.ttvz.kodeling.problems.dto.ProblemResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/problems")
@Tag(name = "problems")
@SecurityRequirement(name = "bearerAuth")
public class ProblemController {
    private final ProblemService service;

    public ProblemController(ProblemService service) {
        this.service = service;
    }

    @GetMapping(value = "/{slug}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getProblem", summary = "Get a published problem and its visible tests")
    @ApiResponse(responseCode = "200", description = "Accessible problem", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Authentication required",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Problem locked or account access restricted",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "No visible published problem with this slug",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public ProblemResponse getProblem(@Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal,
                                      @PathVariable String slug) {
        return service.get(principal.id(), slug);
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listProblems", summary = "List published problems grouped by stage and sector")
    @ApiResponse(responseCode = "200", description = "Page of matching problems", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid query parameter",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Authentication required",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Account access is restricted",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public ProblemPage listProblems(
        @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal,
        @RequestParam(required = false) UUID stageId,
        @RequestParam(required = false) UUID sectorId,
        @RequestParam(required = false) ProblemDifficulty difficulty,
        @RequestParam(required = false) String tag,
        @Parameter(description = "Case-insensitive literal substring of the published title or slug")
        @RequestParam(required = false) String q,
        @RequestParam(required = false) Boolean solved,
        @RequestParam(required = false) Boolean locked,
        @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
        @RequestParam(defaultValue = "0") int page,
        @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100",
            defaultValue = "20"))
        @RequestParam(defaultValue = "20") int size,
        @Parameter(description = "Within each sector: position, title, difficulty or baseXp followed by ,asc or ,desc")
        @RequestParam(defaultValue = "position,asc") String sort
    ) {
        return service.list(principal.id(),
            new ProblemListQuery(stageId, sectorId, difficulty, tag, q, solved, locked, page, size, sort));
    }
}
