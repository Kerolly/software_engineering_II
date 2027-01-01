package com.ttvz.kodeling.gamification;

import java.util.List;

/** Levels 1 to 6, in order; their thresholds are settings. */
public enum Rank {
    CADET,
    PILOT,
    NAVIGATOR,
    ENGINEER,
    CAPTAIN,
    COMMANDER;

    public static int level(int xp, List<Integer> thresholds) {
        int level = 1;
        while (level < thresholds.size() && xp >= thresholds.get(level)) {
            level++;
        }
        return level;
    }
}
