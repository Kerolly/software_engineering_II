package com.ttvz.kodeling.problems;

public final class Scoring {
    private Scoring() {
    }

    /** XP of a first solve after revealing {@code hints} hints, rounded down and never below 0. */
    public static int xp(int base, int hints, int penaltyPercent) {
        return base * Math.max(0, 100 - penaltyPercent * hints) / 100;
    }
}
