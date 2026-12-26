package com.ttvz.kodeling.problems.dto;

import com.ttvz.kodeling.problems.ProblemDifficulty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

public record ProblemPage(
    List<Stage> items, int page, int size,
    @Schema(description = "Number of matching problems across all pages") long totalItems,
    long totalPages
) {
    public record Stage(UUID id, String name, int position, String language, List<Sector> sectors) {
    }

    public record Sector(UUID id, String name, int position, List<Summary> problems) {
    }

    public record Summary(
        String slug, String title, int position, ProblemDifficulty difficulty, int baseXp,
        List<String> tags, boolean solved, boolean locked,
        @Schema(types = {"string", "null"}) String unlockMessage
    ) {
    }
}
