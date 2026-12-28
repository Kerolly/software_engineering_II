package com.ttvz.kodeling.problems;

public enum ProblemDifficulty {
    EASY(10),
    MEDIUM(20),
    HARD(40);

    private final int baseXp;

    ProblemDifficulty(int baseXp) {
        this.baseXp = baseXp;
    }

    public int baseXp() {
        return baseXp;
    }
}
