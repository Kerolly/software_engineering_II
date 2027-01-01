package com.ttvz.kodeling.gamification.dto;

import com.ttvz.kodeling.gamification.LeaderboardPeriod;
import com.ttvz.kodeling.gamification.Rank;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(requiredProperties = {"period", "timeZone", "startsAt", "resetsAt", "top", "me", "xpToTop10"})
public record LeaderboardResponse(
    LeaderboardPeriod period, String timeZone, Instant startsAt, Instant resetsAt,
    List<LeaderboardEntry> top, LeaderboardEntry me, long xpToTop10
) {
    @Schema(requiredProperties = {"position", "displayName", "rank", "periodXp", "currentStreak"})
    public record LeaderboardEntry(long position, String displayName, Rank rank, long periodXp, int currentStreak) {
    }
}
