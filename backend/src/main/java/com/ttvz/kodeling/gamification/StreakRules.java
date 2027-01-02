package com.ttvz.kodeling.gamification;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** docs/design/flows.md, section 6. Days are calendar days in the user's time zone. */
public final class StreakRules {
    private StreakRules() {
    }

    /** {@code frozenDay} is the missed day that a freeze covered, or null. */
    record Step(int current, LocalDate lastDay, LocalDate frozenDay) {
    }

    static Step accept(int current, LocalDate lastDay, boolean freeze, LocalDate today) {
        if (lastDay == null) {
            return new Step(1, today, null);
        }
        long gap = ChronoUnit.DAYS.between(lastDay, today);
        // Not positive after a move to a western time zone: the same day, never a step back.
        if (gap <= 0) {
            return new Step(current, lastDay, null);
        }
        if (gap == 1) {
            return new Step(current + 1, today, null);
        }
        if (gap == 2 && freeze) {
            return new Step(current + 1, today, today.minusDays(1));
        }
        return new Step(1, today, null);
    }

    /** The streak as of today: 0 once it can no longer be continued. */
    public static int current(int stored, LocalDate lastDay, boolean freeze, LocalDate today) {
        if (lastDay == null) {
            return 0;
        }
        long gap = ChronoUnit.DAYS.between(lastDay, today);
        return gap <= 1 || (gap == 2 && freeze) ? stored : 0;
    }
}
