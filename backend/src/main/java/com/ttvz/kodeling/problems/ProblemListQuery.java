package com.ttvz.kodeling.problems;

import com.ttvz.kodeling.common.exception.BadRequestException;
import java.util.Map;
import java.util.UUID;

record ProblemListQuery(
    UUID stageId, UUID sectorId, ProblemDifficulty difficulty, String tag, String q,
    Boolean solved, Boolean locked, int page, int size, String sort
) {
    private static final Map<String, String> SORT_COLUMNS = Map.of(
        "position", "position",
        "title", "title",
        "difficulty", "array_position(ARRAY['EASY','MEDIUM','HARD'], difficulty)",
        "baseXp", "base_xp"
    );

    ProblemListQuery {
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("page must be nonnegative and size must be between 1 and 100");
        }
        q = q == null ? "" : q.strip();
    }

    String orderBy() {
        String[] parts = sort.split(",", -1);
        if (parts.length != 2 || !SORT_COLUMNS.containsKey(parts[0])
            || !("asc".equals(parts[1]) || "desc".equals(parts[1]))) {
            throw new BadRequestException(
                "sort must be position, title, difficulty or baseXp followed by ,asc or ,desc");
        }
        return SORT_COLUMNS.get(parts[0]) + ("desc".equals(parts[1]) ? " DESC" : " ASC");
    }
}
