package com.ttvz.kodeling.gamification;

import com.ttvz.kodeling.gamification.dto.ProgressResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class GamificationRepository {
    private static final String FIRST_TRY = """
        SELECT count(*) FROM (
            SELECT DISTINCT ON (problem_id) problem_id, status, submitted_at FROM submissions
            WHERE user_id = :userId AND status <> 'INTERNAL_ERROR'
            ORDER BY problem_id, submitted_at, id
        ) first
        WHERE first.status = 'ACCEPTED' AND NOT EXISTS (
            SELECT 1 FROM hint_reveals hr
            JOIN hints h ON h.id = hr.hint_id
            JOIN problem_revisions r ON r.id = h.problem_revision_id
            WHERE hr.user_id = :userId AND r.problem_id = first.problem_id AND hr.revealed_at < first.submitted_at)
        """;

    private static final String SECTORS = """
        SELECT count(*) AS total,
               count(*) FILTER (WHERE EXISTS (SELECT 1 FROM submissions s WHERE s.user_id = :userId
                   AND s.problem_id = p.id AND s.status = 'ACCEPTED')) AS solved
        FROM problems p
        JOIN sectors sec ON sec.id = p.sector_id
        JOIN stages st ON st.id = sec.stage_id
        JOIN languages l ON l.id = st.language_id
        WHERE p.status = 'PUBLISHED' AND l.enabled AND l.archived_at IS NULL AND st.status = 'LIVE'
          AND sec.archived_at IS NULL AND EXISTS (
              SELECT 1 FROM problem_revisions r WHERE r.problem_id = p.id AND r.status = 'PUBLISHED')
        GROUP BY sec.id
        """;

    private final JdbcClient jdbc;

    GamificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Locks the user until the transaction ends. NO KEY: submission inserts only need the key. */
    Learner lock(UUID userId) {
        return learner(userId, " FOR NO KEY UPDATE");
    }

    Learner learner(UUID userId) {
        return learner(userId, "");
    }

    private Learner learner(UUID userId, String lock) {
        return jdbc.sql("SELECT xp, time_zone, status, clock_timestamp() AS now FROM users WHERE id = :userId" + lock)
            .param("userId", userId)
            .query((rs, row) -> new Learner(userId, rs.getInt("xp"), rs.getString("time_zone"),
                "BLOCKED".equals(rs.getString("status")), rs.getTimestamp("now").toInstant()))
            .single();
    }

    List<Standing> standings(UUID userId, Instant start, Instant end, int topSize) {
        return jdbc.sql("""
            WITH scores AS (
                SELECT u.id, COALESCE(SUM(e.xp_awarded), 0) AS period_xp
                FROM users u LEFT JOIN xp_events e ON e.user_id = u.id
                    AND e.awarded_at >= :start AND e.awarded_at < :end
                WHERE u.status = 'ACTIVE'
                GROUP BY u.id
            ), ranked AS (
                SELECT id, period_xp, ROW_NUMBER() OVER (ORDER BY period_xp DESC, id ASC) AS position
                FROM scores
            )
            SELECT r.position, r.period_xp, r.id, :userId < r.id AS viewer_wins_tie,
                   u.display_name, u.xp, u.time_zone, s.current_streak, s.last_active_day, s.freezes_available
            FROM ranked r JOIN users u ON u.id = r.id
            LEFT JOIN user_streaks s ON s.user_id = r.id
            WHERE r.position <= :topSize OR r.id = :userId
            ORDER BY r.position
            """).param("userId", userId).param("start", Timestamp.from(start)).param("end", Timestamp.from(end))
            .param("topSize", topSize)
            .query((rs, row) -> new Standing(rs.getObject("id", UUID.class), rs.getLong("position"),
                rs.getLong("period_xp"), rs.getBoolean("viewer_wins_tie"), rs.getString("display_name"),
                rs.getInt("xp"), rs.getString("time_zone"), rs.getInt("current_streak"),
                rs.getObject("last_active_day", LocalDate.class), rs.getInt("freezes_available") > 0)).list();
    }

    record Standing(UUID id, long position, long periodXp, boolean viewerWinsTie, String displayName,
                    int totalXp, String timeZone, int streak, LocalDate lastDay, boolean hasFreeze) {
    }

    Streak streak(UUID userId) {
        return jdbc.sql("SELECT current_streak, longest_streak, last_active_day, freezes_available "
                + "FROM user_streaks WHERE user_id = :userId")
            .param("userId", userId)
            .query((rs, row) -> new Streak(rs.getInt("current_streak"), rs.getInt("longest_streak"),
                rs.getObject("last_active_day", LocalDate.class), rs.getInt("freezes_available")))
            .optional().orElse(new Streak(0, 0, null, 0));
    }

    void saveStreak(UUID userId, Streak streak) {
        jdbc.sql("""
            INSERT INTO user_streaks (user_id, current_streak, longest_streak, last_active_day, freezes_available)
            VALUES (:userId, :current, :longest, :day, :freezes)
            ON CONFLICT (user_id) DO UPDATE SET current_streak = :current, longest_streak = :longest,
                last_active_day = :day, freezes_available = :freezes
            """).param("userId", userId).param("current", streak.current()).param("longest", streak.longest())
            .param("day", streak.lastDay()).param("freezes", streak.freezes()).update();
    }

    void addAccepted(UUID userId, LocalDate day) {
        jdbc.sql("""
            INSERT INTO activity_days (user_id, day, accepted_count) VALUES (:userId, :day, 1)
            ON CONFLICT (user_id, day) DO UPDATE SET accepted_count = activity_days.accepted_count + 1
            """).param("userId", userId).param("day", day).update();
    }

    void markFrozen(UUID userId, LocalDate day) {
        jdbc.sql("""
            INSERT INTO activity_days (user_id, day, freeze_used) VALUES (:userId, :day, TRUE)
            ON CONFLICT (user_id, day) DO UPDATE SET freeze_used = TRUE
            """).param("userId", userId).param("day", day).update();
    }

    boolean everUsedFreeze(UUID userId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM activity_days WHERE user_id = :userId AND freeze_used)")
            .param("userId", userId).query(Boolean.class).single();
    }

    List<ProgressResponse.ActivityDay> activity(UUID userId, LocalDate from) {
        return jdbc.sql("SELECT day, accepted_count, freeze_used FROM activity_days "
                + "WHERE user_id = :userId AND day >= :from ORDER BY day")
            .param("userId", userId).param("from", from)
            .query((rs, row) -> new ProgressResponse.ActivityDay(rs.getObject("day", LocalDate.class),
                rs.getInt("accepted_count"), rs.getBoolean("freeze_used"))).list();
    }

    Solve solve(UUID submissionId) {
        return jdbc.sql("""
            SELECT s.problem_id, r.difficulty, s.submitted_at,
                   NOT EXISTS (SELECT 1 FROM submissions o WHERE o.user_id = s.user_id
                       AND o.problem_id = s.problem_id AND o.status = 'ACCEPTED' AND o.id <> s.id)
                   AND NOT EXISTS (SELECT 1 FROM xp_events e WHERE e.user_id = s.user_id
                       AND e.problem_id = s.problem_id) AS first
            FROM submissions s JOIN problem_revisions r ON r.id = s.problem_revision_id
            WHERE s.id = :id
            """).param("id", submissionId).query((rs, row) -> new Solve(rs.getObject("problem_id", UUID.class),
                rs.getString("difficulty"), rs.getTimestamp("submitted_at").toInstant(), rs.getBoolean("first")))
            .single();
    }

    int hintsBefore(UUID userId, UUID problemId, Instant before) {
        return jdbc.sql("""
            SELECT count(DISTINCT h.position) FROM hint_reveals hr
            JOIN hints h ON h.id = hr.hint_id
            JOIN problem_revisions r ON r.id = h.problem_revision_id
            WHERE hr.user_id = :userId AND r.problem_id = :problemId AND hr.revealed_at < :before
            """).param("userId", userId).param("problemId", problemId).param("before", Timestamp.from(before))
            .query(Integer.class).single();
    }

    long xpBetween(UUID userId, Instant from, Instant to) {
        return jdbc.sql("SELECT coalesce(sum(xp_awarded), 0) FROM xp_events "
                + "WHERE user_id = :userId AND awarded_at >= :from AND awarded_at < :to")
            .param("userId", userId).param("from", Timestamp.from(from)).param("to", Timestamp.from(to))
            .query(Long.class).single();
    }

    void insertXpEvent(UUID userId, UUID problemId, UUID submissionId, int base, int hints, int awarded,
                       Instant at) {
        jdbc.sql("""
            INSERT INTO xp_events (user_id, problem_id, submission_id, base_xp, hints_used, xp_awarded, awarded_at)
            VALUES (:userId, :problemId, :submissionId, :base, :hints, :awarded, :at)
            """).param("userId", userId).param("problemId", problemId).param("submissionId", submissionId)
            .param("base", base).param("hints", hints).param("awarded", awarded).param("at", Timestamp.from(at))
            .update();
    }

    void saveXp(UUID userId, int xp, int level) {
        jdbc.sql("UPDATE users SET xp = :xp, level = :level WHERE id = :userId")
            .param("xp", xp).param("level", level).param("userId", userId).update();
    }

    List<Badge> badges(UUID userId) {
        return jdbc.sql("""
            SELECT b.id, b.code, b.name, b.description, b.rule_type, b.threshold, b.enabled, u.awarded_at
            FROM badges b LEFT JOIN user_badges u ON u.badge_id = b.id AND u.user_id = :userId
            ORDER BY b.code
            """).param("userId", userId).query((rs, row) -> new Badge(rs.getObject("id", UUID.class),
                rs.getString("code"), rs.getString("name"), rs.getString("description"), rs.getString("rule_type"),
                rs.getInt("threshold"), rs.getBoolean("enabled"),
                Optional.ofNullable(rs.getTimestamp("awarded_at")).map(Timestamp::toInstant).orElse(null))).list();
    }

    boolean award(UUID userId, UUID badgeId) {
        return jdbc.sql("INSERT INTO user_badges (user_id, badge_id) VALUES (:userId, :badgeId) "
                + "ON CONFLICT DO NOTHING")
            .param("userId", userId).param("badgeId", badgeId).update() == 1;
    }

    long solved(UUID userId) {
        return jdbc.sql("SELECT count(DISTINCT problem_id) FROM submissions "
                + "WHERE user_id = :userId AND status = 'ACCEPTED'")
            .param("userId", userId).query(Long.class).single();
    }

    long solved(UUID userId, String difficulty) {
        return jdbc.sql("""
            SELECT count(DISTINCT s.problem_id) FROM submissions s
            JOIN problem_revisions r ON r.id = s.problem_revision_id
            WHERE s.user_id = :userId AND s.status = 'ACCEPTED' AND r.difficulty = :difficulty
            """).param("userId", userId).param("difficulty", difficulty).query(Long.class).single();
    }

    long solvedOnFirstTry(UUID userId) {
        return jdbc.sql(FIRST_TRY).param("userId", userId).query(Long.class).single();
    }

    /** Solved and total problems of every visible sector that has problems. */
    List<Sector> sectors(UUID userId) {
        return jdbc.sql(SECTORS).param("userId", userId)
            .query((rs, row) -> new Sector(rs.getInt("solved"), rs.getInt("total"))).list();
    }

    void unlockStage(UUID userId, UUID stageId) {
        jdbc.sql("INSERT INTO user_stage_unlocks (user_id, stage_id) VALUES (:userId, :stageId) "
                + "ON CONFLICT DO NOTHING")
            .param("userId", userId).param("stageId", stageId).update();
    }

    record Learner(UUID id, int xp, String timeZone, boolean blocked, Instant now) {
    }

    record Streak(int current, int longest, LocalDate lastDay, int freezes) {
    }

    record Solve(UUID problemId, String difficulty, Instant submittedAt, boolean first) {
    }

    record Badge(UUID id, String code, String name, String description, String ruleType, int threshold,
                 boolean enabled, Instant earnedAt) {
    }

    record Sector(int solved, int total) {
    }
}
