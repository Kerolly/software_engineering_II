package com.ttvz.kodeling.submissions;

import com.ttvz.kodeling.auth.UserPrincipal;
import com.ttvz.kodeling.submissions.dto.CreateSubmissionRequest;
import com.ttvz.kodeling.submissions.dto.CreateSubmissionResponse;
import com.ttvz.kodeling.submissions.dto.SubmissionPage;
import com.ttvz.kodeling.submissions.dto.SubmissionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/submissions")
@Tag(name = "submissions")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Authentication required",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
public class SubmissionController {
    private final SubmissionService service;

    SubmissionController(SubmissionService service) {
        this.service = service;
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "createSubmission", summary = "Submit a solution to be graded on the server")
    @ApiResponse(responseCode = "202", description = "Accepted for grading; poll the Location",
        useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid request or code too large",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Problem locked or account access restricted",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "No visible published problem with this slug",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "The problem has no tests",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "Too many submissions; see Retry-After",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "The grader is busy; see Retry-After",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<CreateSubmissionResponse> createSubmission(
        @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal,
        @Valid @RequestBody CreateSubmissionRequest request
    ) {
        UUID id = service.create(principal.id(), request);
        var location = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}").build(id);
        // A relative Location stays correct behind the frontend host's /api rewrite.
        return ResponseEntity.accepted().header("Location", location.getRawPath())
            .body(new CreateSubmissionResponse(id, SubmissionStatus.PENDING));
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getSubmission", summary = "Get one of your submissions and its test results")
    @ApiResponse(responseCode = "200", description = "The submission", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Account access is restricted",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "You have no submission with this id",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public SubmissionResponse getSubmission(
        @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal,
        @PathVariable UUID id
    ) {
        return service.get(principal.id(), id);
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listSubmissions", summary = "List your submissions for a problem, newest first")
    @ApiResponse(responseCode = "200", description = "Page of submissions", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid query parameter",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Account access is restricted",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public SubmissionPage listSubmissions(
        @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal,
        @RequestParam String problemSlug,
        @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
        @RequestParam(defaultValue = "0") int page,
        @Parameter(schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100",
            defaultValue = "20"))
        @RequestParam(defaultValue = "20") int size
    ) {
        return service.list(principal.id(), problemSlug, page, size);
    }
}
