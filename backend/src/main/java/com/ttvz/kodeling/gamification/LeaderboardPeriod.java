package com.ttvz.kodeling.gamification;

import com.ttvz.kodeling.common.exception.BadRequestException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

public enum LeaderboardPeriod {
    WEEK, MONTH, YEAR;

    static LeaderboardPeriod parse(String value) {
        return switch (value) {
            case null -> WEEK;
            case "week" -> WEEK;
            case "month" -> MONTH;
            case "year" -> YEAR;
            default -> throw new BadRequestException("period must be week, month or year");
        };
    }

    LocalDate start(LocalDate today) {
        return switch (this) {
            case WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> today.withDayOfMonth(1);
            case YEAR -> today.withDayOfYear(1);
        };
    }

    LocalDate nextStart(LocalDate start) {
        return switch (this) {
            case WEEK -> start.plusWeeks(1);
            case MONTH -> start.plusMonths(1);
            case YEAR -> start.plusYears(1);
        };
    }
}
