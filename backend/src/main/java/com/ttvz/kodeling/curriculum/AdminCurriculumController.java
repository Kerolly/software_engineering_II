package com.ttvz.kodeling.curriculum;

import com.ttvz.kodeling.config.WebMvcConfig;
import com.ttvz.kodeling.curriculum.AdminCurriculumService.Group;
import com.ttvz.kodeling.curriculum.CurriculumDtos.CreateLanguage;
import com.ttvz.kodeling.curriculum.CurriculumDtos.CurriculumTree;
import com.ttvz.kodeling.curriculum.CurriculumDtos.CurriculumName;
import com.ttvz.kodeling.curriculum.CurriculumDtos.CurriculumOrder;
import com.ttvz.kodeling.curriculum.CurriculumDtos.Language;
import com.ttvz.kodeling.curriculum.CurriculumDtos.Sector;
import com.ttvz.kodeling.curriculum.CurriculumDtos.Stage;
import com.ttvz.kodeling.curriculum.CurriculumDtos.UpdateLanguage;
import com.ttvz.kodeling.curriculum.CurriculumDtos.UpdateStage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/admin", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "admin-curriculum")
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "400", description = "Invalid request",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "401", description = "Authentication required",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "403", description = "Administrator access required",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "404", description = "Curriculum resource or parent not found",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(responseCode = "409", description = "Conflict with the current curriculum",
    content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
        schema = @Schema(implementation = ProblemDetail.class)))
public class AdminCurriculumController {
    private final AdminCurriculumService service;

    AdminCurriculumController(AdminCurriculumService service) {
        this.service = service;
    }

    @GetMapping("/curriculum")
    @Operation(operationId = "getAdminCurriculum", summary = "Read the ordered curriculum, including archived entries")
    @ApiResponse(responseCode = "200", description = "Complete curriculum tree", useReturnTypeSchema = true)
    public CurriculumTree getAdminCurriculum() {
        return service.tree();
    }

    @PostMapping("/languages")
    @Operation(operationId = "createLanguage", summary = "Append a language to its group")
    @ApiResponse(responseCode = "201", description = "Created language", useReturnTypeSchema = true,
        headers = @Header(name = "Location", schema = @Schema(type = "string", format = "uri-reference")))
    public ResponseEntity<Language> createLanguage(
        @Valid @RequestBody CreateLanguage request) {
        Language created = service.createLanguage(request);
        return ResponseEntity.created(URI.create(WebMvcConfig.API_PREFIX + "/admin/languages/" + created.id()))
            .body(created);
    }

    @PatchMapping("/languages/{id}")
    @Operation(operationId = "updateLanguage", summary = "Edit an unarchived language")
    @ApiResponse(responseCode = "200", description = "Updated language", useReturnTypeSchema = true)
    public Language updateLanguage(@PathVariable UUID id, @Valid @RequestBody UpdateLanguage request) {
        return service.updateLanguage(id, request);
    }

    @PutMapping("/languages/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "updateLanguageOrder", summary = "Replace the order of unarchived languages")
    @ApiResponse(responseCode = "204", description = "Order applied", content = @Content)
    public void updateLanguageOrder(@Valid @RequestBody CurriculumOrder request) {
        service.reorder(Group.LANGUAGES, null, request.orderedIds());
    }

    @DeleteMapping("/languages/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "archiveLanguage", summary = "Archive a language while preserving its descendants")
    @ApiResponse(responseCode = "204", description = "Archived or already archived", content = @Content)
    public void archiveLanguage(@PathVariable UUID id) {
        service.archiveLanguage(id);
    }

    @PostMapping("/languages/{languageId}/stages")
    @Operation(operationId = "createStage", summary = "Append a stage to its group")
    @ApiResponse(responseCode = "201", description = "Created stage", useReturnTypeSchema = true,
        headers = @Header(name = "Location", schema = @Schema(type = "string", format = "uri-reference")))
    public ResponseEntity<Stage> createStage(@PathVariable UUID languageId,
        @Valid @RequestBody CurriculumName request) {
        Stage created = service.createStage(languageId, request.name());
        return ResponseEntity.created(URI.create(WebMvcConfig.API_PREFIX + "/admin/stages/" + created.id()))
            .body(created);
    }

    @PatchMapping("/stages/{id}")
    @Operation(operationId = "updateStage", summary = "Edit an unarchived stage")
    @ApiResponse(responseCode = "200", description = "Updated stage", useReturnTypeSchema = true)
    public Stage updateStage(@PathVariable UUID id, @Valid @RequestBody UpdateStage request) {
        return service.updateStage(id, request);
    }

    @PutMapping("/languages/{languageId}/stages/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "updateStageOrder", summary = "Replace the order of unarchived stages")
    @ApiResponse(responseCode = "204", description = "Order applied", content = @Content)
    public void updateStageOrder(@PathVariable UUID languageId, @Valid @RequestBody CurriculumOrder request) {
        service.reorder(Group.STAGES, languageId, request.orderedIds());
    }

    @DeleteMapping("/stages/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "archiveStage", summary = "Archive a stage while preserving its descendants")
    @ApiResponse(responseCode = "204", description = "Archived or already archived", content = @Content)
    public void archiveStage(@PathVariable UUID id) {
        service.archiveStage(id);
    }

    @PostMapping("/stages/{stageId}/sectors")
    @Operation(operationId = "createSector", summary = "Append a sector to its group")
    @ApiResponse(responseCode = "201", description = "Created sector", useReturnTypeSchema = true,
        headers = @Header(name = "Location", schema = @Schema(type = "string", format = "uri-reference")))
    public ResponseEntity<Sector> createSector(@PathVariable UUID stageId,
        @Valid @RequestBody CurriculumName request) {
        Sector created = service.createSector(stageId, request.name());
        return ResponseEntity.created(URI.create(WebMvcConfig.API_PREFIX + "/admin/sectors/" + created.id()))
            .body(created);
    }

    @PatchMapping("/sectors/{id}")
    @Operation(operationId = "updateSector", summary = "Edit an unarchived sector")
    @ApiResponse(responseCode = "200", description = "Updated sector", useReturnTypeSchema = true)
    public Sector updateSector(@PathVariable UUID id, @Valid @RequestBody CurriculumName request) {
        return service.updateSector(id, request.name());
    }

    @PutMapping("/stages/{stageId}/sectors/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "updateSectorOrder", summary = "Replace the order of unarchived sectors")
    @ApiResponse(responseCode = "204", description = "Order applied", content = @Content)
    public void updateSectorOrder(@PathVariable UUID stageId, @Valid @RequestBody CurriculumOrder request) {
        service.reorder(Group.SECTORS, stageId, request.orderedIds());
    }

    @DeleteMapping("/sectors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "archiveSector", summary = "Archive a sector while preserving its descendants")
    @ApiResponse(responseCode = "204", description = "Archived or already archived", content = @Content)
    public void archiveSector(@PathVariable UUID id) {
        service.archiveSector(id);
    }
}
