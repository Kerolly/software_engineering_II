package com.ttvz.kodeling.problems.admin;

import com.ttvz.kodeling.config.WebMvcConfig;
import com.ttvz.kodeling.auth.UserPrincipal;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.AdminProblemEditor;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.AdminProblemPage;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.ProblemStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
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
@RequestMapping(value = "/admin/problems", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "admin-problems")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "400", description = "Invalid editor input or query parameters",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "401", description = "Authentication required",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "403", description = "Administrator access required",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
public class AdminProblemController {
    private final AdminProblemService service;
    private final AdminProblemReader reader;
    private final AdminGradingService grading;

    AdminProblemController(AdminProblemService service, AdminProblemReader reader, AdminGradingService grading) {
        this.service = service;
        this.reader = reader;
        this.grading = grading;
    }

    @GetMapping
    @Operation(operationId = "listAdminProblems", summary = "Page through problems with their editor metadata",
        description = "A published problem with pending edits appears in both DRAFT and PUBLISHED filters. "
            + "Archived problems appear only in ARCHIVED or the unfiltered list.")
    @ApiResponse(responseCode = "200", description = "Problem summaries", useReturnTypeSchema = true)
    public AdminProblemPage list(@RequestParam(required = false) ProblemStatus status,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size) {
        return reader.list(status, page, size);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getAdminProblem", summary = "Open the draft or current revision in the editor")
    @ApiResponse(responseCode = "200", description = "Editor data", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Problem not found", content = @Content(
        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminProblemEditor get(@PathVariable UUID id) {
        return reader.editor(id);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "createAdminProblem", summary = "Create an incomplete draft in a sector",
        description = "Only sectorId is required. Omit position to append within the sector.")
    @ApiResponse(responseCode = "201", description = "Draft created", useReturnTypeSchema = true,
        headers = @Header(name = "Location", schema = @Schema(type = "string", format = "uri-reference")))
    @ApiResponse(responseCode = "404", description = "Sector not found", content = @Content(
        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Placement, slug or archived curriculum conflict",
        content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
            schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<AdminProblemEditor> create(@RequestBody DraftChanges request) {
        var editor = service.create(request);
        return ResponseEntity.created(URI.create(WebMvcConfig.API_PREFIX + "/admin/problems/" + editor.problem().id()))
            .body(editor);
    }

    @PatchMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "updateAdminProblem", summary = "Save partial editor changes to the draft")
    @ApiResponse(responseCode = "200", description = "Saved draft", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Problem or sector not found", content = @Content(
        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "Draft or placement conflict", content = @Content(
        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public AdminProblemEditor update(@PathVariable UUID id, @RequestBody DraftChanges request) {
        return service.edit(id, request);
    }

    @PostMapping(value = "/{id}/dry-run", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "dryRunAdminProblem", summary = "Evaluate editor code or the saved reference solution")
    @GradeResponses
    @ApiResponse(responseCode = "200", description = "Per-test results in curriculum test order",
        useReturnTypeSchema = true)
    public Grading.GradeReport dryRun(@PathVariable UUID id, @RequestBody Grading.DryRunInput body,
                                      @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal) {
        return grading.dryRun(id, principal.id(), body);
    }

    @PostMapping("/{id}/publish")
    @Operation(operationId = "publishAdminProblem", summary = "Verify and publish the current draft atomically")
    @GradeResponses
    @ApiResponse(responseCode = "200", description = "Published editor resource", useReturnTypeSchema = true)
    public AdminProblemEditor publish(@PathVariable UUID id,
                                      @Parameter(hidden = true) @AuthenticationPrincipal UserPrincipal principal) {
        return grading.publish(id, principal.id());
    }

    @ExceptionHandler(GradeFailure.class)
    ResponseEntity<ProblemDetail> gradeFailure(GradeFailure failure) {
        var response = ResponseEntity.status(failure.problem.getStatus())
            .contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (failure.retryAfter > 0) {
            response.header(HttpHeaders.RETRY_AFTER, Integer.toString(failure.retryAfter));
        }
        return response.body(failure.problem);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "archiveAdminProblem", summary = "Archive a problem while retaining its revisions")
    @ApiResponse(responseCode = "204", description = "Archived or already archived", content = @Content)
    @ApiResponse(responseCode = "404", description = "Problem not found", content = @Content(
        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = ProblemDetail.class)))
    public void archive(@PathVariable UUID id) {
        service.archive(id);
    }
}
