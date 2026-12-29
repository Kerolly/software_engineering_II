package com.ttvz.kodeling.problems.dto;

import com.ttvz.kodeling.problems.ProblemDifficulty;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ProblemResponse(
    String slug, String title, String language, ProblemDifficulty difficulty, int baseXp, List<String> tags,
    boolean solved, boolean locked, @Schema(types = {"string", "null"}) String unlockMessage,
    String statementMarkdown, String starterCode, List<TestCase> testCases, int hintCount, int revealedHints,
    @Schema(types = {"integer", "null"},
        description = "XP of a solve if one more hint is revealed, before the daily cap") Integer xpAfterNextHint
) {
    public record TestCase(int position, List<Object> args,
                           @Schema(types = {"object", "array", "string", "number", "boolean", "null"}) Object expected,
                           String description) {
    }
}
