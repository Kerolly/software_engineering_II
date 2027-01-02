package com.ttvz.kodeling.gamification;

import com.ttvz.kodeling.gamification.dto.LeaderboardResponse;
import com.ttvz.kodeling.gamification.dto.LeaderboardResponse.LeaderboardEntry;
import com.ttvz.kodeling.settings.SettingsReader;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

@Service
public class LeaderboardService {
    private static final int TOP_SIZE = 10;
    private final GamificationRepository repository;
    private final SettingsReader settings;

    LeaderboardService(GamificationRepository repository, SettingsReader settings) {
        this.repository = repository;
        this.settings = settings;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public LeaderboardResponse leaderboard(UUID userId, LeaderboardPeriod period) {
        var viewer = repository.learner(userId);
        // A block can commit between authentication and the start of this read transaction.
        if (viewer.blocked()) {
            var problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access denied");
            problem.setType(URI.create("https://kodeling/errors/forbidden"));
            throw new ErrorResponseException(HttpStatus.FORBIDDEN, problem, null);
        }
        ZoneId zone = ZoneId.of(viewer.timeZone());
        LocalDate first = period.start(LocalDate.ofInstant(viewer.now(), zone));
        Instant start = first.atStartOfDay(zone).toInstant();
        Instant end = period.nextStart(first).atStartOfDay(zone).toInstant();
        var standings = repository.standings(userId, start, end, TOP_SIZE);
        var thresholds = settings.rankThresholds();
        var top = new ArrayList<LeaderboardEntry>(TOP_SIZE);
        LeaderboardEntry me = null;
        long xpNeededAtCutoff = 0;
        for (var row : standings) {
            var rank = Rank.values()[Rank.level(row.totalXp(), thresholds) - 1];
            LocalDate today = LocalDate.ofInstant(viewer.now(), ZoneId.of(row.timeZone()));
            int streak = StreakRules.current(row.streak(), row.lastDay(), row.hasFreeze(), today);
            var entry = new LeaderboardEntry(row.position(), row.displayName(), rank, row.periodXp(), streak);
            if (row.position() <= TOP_SIZE) {
                top.add(entry);
            }
            if (row.position() == TOP_SIZE) {
                xpNeededAtCutoff = row.periodXp() + (row.viewerWinsTie() ? 0 : 1);
            }
            if (row.id().equals(userId)) {
                me = entry;
            }
        }
        if (me == null) {
            throw new IllegalStateException("Active viewer missing from leaderboard");
        }
        long gap = me.position() <= TOP_SIZE ? 0 : xpNeededAtCutoff - me.periodXp();
        return new LeaderboardResponse(period, viewer.timeZone(), start, end, top, me, gap);
    }
}
