package com.ttvz.kodeling.settings;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public enum IntegerSetting {
    EASY_XP("easyXp", Group.SCORING),
    MEDIUM_XP("mediumXp", Group.SCORING),
    HARD_XP("hardXp", Group.SCORING),
    DAILY_XP_CAP("dailyXpCap", Group.SCORING),
    HINT_XP_PENALTY_PERCENT("hintXpPenaltyPercent", Group.SCORING),
    MAX_HINTS_PER_PROBLEM("maxHintsPerProblem", Group.SCORING),
    CADET_TOTAL_XP("cadetTotalXp", Group.RANKS),
    PILOT_TOTAL_XP("pilotTotalXp", Group.RANKS),
    NAVIGATOR_TOTAL_XP("navigatorTotalXp", Group.RANKS),
    ENGINEER_TOTAL_XP("engineerTotalXp", Group.RANKS),
    CAPTAIN_TOTAL_XP("captainTotalXp", Group.RANKS),
    COMMANDER_TOTAL_XP("commanderTotalXp", Group.RANKS),
    EASY_SOLVES_TO_UNLOCK_MEDIUM("easySolvesToUnlockMedium", Group.ACCESS),
    MEDIUM_SOLVES_TO_UNLOCK_HARD("mediumSolvesToUnlockHard", Group.ACCESS),
    STREAK_FREEZE_UNLOCK_LEVEL("streakFreezeUnlockLevel", Group.ACCESS),
    PREVIOUS_STAGE_SOLVED_PERCENT("previousStageSolvedPercent", Group.ACCESS),
    MAX_CODE_SIZE_BYTES("maxCodeSizeBytes", Group.LIMITS),
    SUBMISSIONS_PER_USER_PER_MINUTE("submissionsPerUserPerMinute", Group.LIMITS);

    public enum Group {
        SCORING, RANKS, ACCESS, LIMITS
    }

    private final String key;
    private final Group group;

    IntegerSetting(String key, Group group) {
        this.key = key;
        this.group = group;
    }

    public String key() {
        return key;
    }

    public Group group() {
        return group;
    }

    static Optional<IntegerSetting> fromKey(String key) {
        return Arrays.stream(values()).filter(setting -> setting.key.equals(key)).findFirst();
    }

    // Ascending level, from Cadet through Commander.
    public static final List<IntegerSetting> RANKS = Arrays.stream(values())
        .filter(setting -> setting.group == Group.RANKS).toList();
}
