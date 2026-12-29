package com.ttvz.kodeling.gamification.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.ttvz.kodeling.gamification.Rank;
import java.util.List;

/**
 * What one accepted submission gave. {@code newRank} is present only when the rank changed. {@code rankXp} is the total
 * XP where {@code rank} starts; rewards stored before it existed do not have it.
 */
public record Reward(int xpEarned, int totalXp, Rank rank,
                     @JsonInclude(JsonInclude.Include.NON_NULL) Integer rankXp,
                     @JsonInclude(JsonInclude.Include.NON_NULL) Rank newRank,
                     @JsonInclude(JsonInclude.Include.NON_NULL) ProgressResponse.NextRank nextRank,
                     List<EarnedBadge> newBadges, int streak, List<Unlock> unlocked) {
    public record EarnedBadge(String code, String name) {
    }

    public enum UnlockType {
        MEDIUM,
        HARD,
        STAGE,
        STREAK_FREEZE
    }

    /** {@code stageName} is present only for {@code STAGE}, {@code problems} only for a difficulty. */
    public record Unlock(UnlockType type, @JsonInclude(JsonInclude.Include.NON_NULL) String stageName,
                         @JsonInclude(JsonInclude.Include.NON_NULL) Long problems) {
    }
}
