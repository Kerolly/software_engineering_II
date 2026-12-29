package com.ttvz.kodeling.gamification.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.ttvz.kodeling.gamification.Rank;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** {@code nextRank} is absent at the highest rank; {@code activity} lists only active or frozen days. */
public record ProgressResponse(
    int xp, int level, Rank rank, @JsonInclude(JsonInclude.Include.NON_NULL) NextRank nextRank,
    int currentStreak, int longestStreak, boolean freezeAvailable, List<BadgeProgress> badges,
    List<ActivityDay> activity
) {
    public record NextRank(Rank rank, int totalXp) {
    }

    public record BadgeProgress(String code, String name, String description,
                                @Schema(types = {"string", "null"}) Instant earnedAt, int progress, int target) {
    }

    public record ActivityDay(LocalDate day, int acceptedCount, boolean freezeUsed) {
    }
}
