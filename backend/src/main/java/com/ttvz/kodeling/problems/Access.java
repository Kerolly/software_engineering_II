package com.ttvz.kodeling.problems;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** What is locked for one user. A solved problem is always open. */
public record Access(long remainingEasy, long remainingMedium, List<Stage> stages) {
    /** {@code missing} and {@code previous} describe why a closed stage is closed. */
    public record Stage(UUID id, String name, boolean open, boolean first, String previous, long missing) {
    }

    public Set<UUID> openStages() {
        return stages.stream().filter(Stage::open).map(Stage::id).collect(Collectors.toSet());
    }

    String message(UUID stageId, ProblemDifficulty difficulty) {
        var stage = stages.stream().filter(candidate -> candidate.id().equals(stageId) && !candidate.open())
            .findFirst();
        if (stage.isPresent()) {
            var closed = stage.get();
            return closed.missing() > 0
                ? "Solve " + closed.missing() + " more " + noun(closed.missing()) + " in " + closed.previous()
                    + " to unlock."
                : "Unlock " + closed.previous() + " first.";
        }
        boolean medium = difficulty == ProblemDifficulty.MEDIUM;
        long remaining = medium ? remainingEasy : remainingMedium;
        return "Solve " + remaining + " more " + (medium ? "Easy " : "Medium ") + noun(remaining) + " to unlock.";
    }

    private static String noun(long count) {
        return count == 1 ? "problem" : "problems";
    }
}
