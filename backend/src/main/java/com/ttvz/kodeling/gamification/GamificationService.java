package com.ttvz.kodeling.gamification;

import com.ttvz.kodeling.gamification.dto.ProgressResponse;
import com.ttvz.kodeling.gamification.dto.Reward;
import com.ttvz.kodeling.problems.Access;
import com.ttvz.kodeling.problems.ProblemDifficulty;
import com.ttvz.kodeling.problems.ProblemService;
import com.ttvz.kodeling.problems.Scoring;
import com.ttvz.kodeling.settings.IntegerSetting;
import com.ttvz.kodeling.settings.SettingsReader;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** XP, rank, streak, badges and unlocks. Everything comes from verdicts the server stored itself. */
@Service
public class GamificationService {
    private static final int ACTIVITY_DAYS = 26 * 7;
    private static final List<IntegerSetting> THRESHOLDS = List.of(IntegerSetting.CADET_TOTAL_XP,
        IntegerSetting.PILOT_TOTAL_XP, IntegerSetting.NAVIGATOR_TOTAL_XP, IntegerSetting.ENGINEER_TOTAL_XP,
        IntegerSetting.CAPTAIN_TOTAL_XP, IntegerSetting.COMMANDER_TOTAL_XP);

    private final GamificationRepository repository;
    private final ProblemService problems;
    private final SettingsReader settings;

    GamificationService(GamificationRepository repository, ProblemService problems, SettingsReader settings) {
        this.repository = repository;
        this.problems = problems;
        this.settings = settings;
    }

    /** The user as they were before an accepted verdict is stored. Only {@link #award} reads it. */
    public static final class Before {
        private final GamificationRepository.Learner learner;
        private final Access access;

        private Before(GamificationRepository.Learner learner, Access access) {
            this.learner = learner;
            this.access = access;
        }
    }

    /** Call before the submission gets its final status, in the same transaction as {@link #award}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Before lock(UUID userId) {
        return new Before(repository.lock(userId), problems.access(userId));
    }

    /** What an accepted submission gives; null for a blocked user, who earns nothing. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Reward award(Before before, UUID submissionId) {
        var learner = before.learner;
        if (learner.blocked()) {
            return null;
        }
        UUID userId = learner.id();
        ZoneId zone = ZoneId.of(learner.timeZone());
        LocalDate today = LocalDate.ofInstant(learner.now(), zone);

        var streak = repository.streak(userId);
        var step = StreakRules.accept(streak.current(), streak.lastDay(), streak.freezes() > 0, today);
        int freezes = step.frozenDay() == null ? streak.freezes() : streak.freezes() - 1;
        if (step.frozenDay() != null) {
            repository.markFrozen(userId, step.frozenDay());
        }
        repository.addAccepted(userId, step.lastDay());

        var solve = repository.solve(submissionId);
        int earned = solve.first() ? earn(learner, solve, submissionId, today, zone) : 0;
        int xp = learner.xp() + earned;
        int level = level(xp);
        repository.saveXp(userId, xp, level);

        // Granted once, after the streak step, so it cannot cover the day that earned it.
        boolean granted = freezes == 0 && level >= settings.getInt(IntegerSetting.STREAK_FREEZE_UNLOCK_LEVEL)
            && !repository.everUsedFreeze(userId);
        repository.saveStreak(userId, new GamificationRepository.Streak(step.current(),
            Math.max(streak.longest(), step.current()), step.lastDay(), granted ? 1 : freezes));

        var badges = new ArrayList<Reward.EarnedBadge>();
        for (var badge : repository.badges(userId)) {
            if (badge.enabled() && badge.earnedAt() == null
                && value(userId, badge, step.current()) >= badge.threshold()
                && repository.award(userId, badge.id())) {
                badges.add(new Reward.EarnedBadge(badge.code(), badge.name()));
            }
        }

        var rank = Rank.values()[level - 1];
        int rankXp = settings.getInt(THRESHOLDS.get(level - 1));
        var newRank = level > level(learner.xp()) ? rank : null;
        return new Reward(earned, xp, rank, rankXp, newRank, nextRank(level), badges,
            step.current(), unlocked(userId, before.access, granted));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ProgressResponse progress(UUID userId) {
        var learner = repository.learner(userId);
        LocalDate today = today(learner);
        var streak = repository.streak(userId);
        int current = current(streak, today);
        int level = level(learner.xp());
        var badges = repository.badges(userId).stream()
            .filter(badge -> badge.enabled() || badge.earnedAt() != null)
            .map(badge -> progressOf(userId, badge, current))
            .toList();
        return new ProgressResponse(learner.xp(), level, Rank.values()[level - 1], nextRank(level), current,
            streak.longest(), streak.freezes() > 0, badges,
            repository.activity(userId, today.minusDays(ACTIVITY_DAYS - 1)));
    }

    /** Levels are computed when read, so a changed threshold applies at once. */
    public int level(int xp) {
        int level = 1;
        while (level < THRESHOLDS.size() && xp >= settings.getInt(THRESHOLDS.get(level))) {
            level++;
        }
        return level;
    }

    private ProgressResponse.NextRank nextRank(int level) {
        return level == Rank.values().length ? null
            : new ProgressResponse.NextRank(Rank.values()[level], settings.getInt(THRESHOLDS.get(level)));
    }

    @Transactional(readOnly = true)
    public int currentStreak(UUID userId) {
        return current(repository.streak(userId), today(repository.learner(userId)));
    }

    private static LocalDate today(GamificationRepository.Learner learner) {
        return LocalDate.ofInstant(learner.now(), ZoneId.of(learner.timeZone()));
    }

    private static int current(GamificationRepository.Streak streak, LocalDate today) {
        return StreakRules.current(streak.current(), streak.lastDay(), streak.freezes() > 0, today);
    }

    // The event is stored even when the daily cap leaves nothing: the solve happened.
    private int earn(GamificationRepository.Learner learner, GamificationRepository.Solve solve, UUID submissionId,
                     LocalDate today, ZoneId zone) {
        int base = settings.getInt(switch (solve.difficulty()) {
            case "EASY" -> IntegerSetting.EASY_XP;
            case "MEDIUM" -> IntegerSetting.MEDIUM_XP;
            default -> IntegerSetting.HARD_XP;
        });
        int hints = repository.hintsBefore(learner.id(), solve.problemId(), solve.submittedAt());
        long today0 = repository.xpBetween(learner.id(), today.atStartOfDay(zone).toInstant(),
            today.plusDays(1).atStartOfDay(zone).toInstant());
        long room = Math.max(0, settings.getInt(IntegerSetting.DAILY_XP_CAP) - today0);
        int awarded = (int) Math.min(room,
            Scoring.xp(base, hints, settings.getInt(IntegerSetting.HINT_XP_PENALTY_PERCENT)));
        repository.insertXpEvent(learner.id(), solve.problemId(), submissionId, base, hints, awarded, learner.now());
        return awarded;
    }

    private List<Reward.Unlock> unlocked(UUID userId, Access before, boolean freeze) {
        var after = problems.access(userId);
        var unlocked = new ArrayList<Reward.Unlock>();
        if (before.remainingEasy() > 0 && after.remainingEasy() == 0) {
            unlocked.add(new Reward.Unlock(Reward.UnlockType.MEDIUM, null,
                problems.openUnsolved(userId, ProblemDifficulty.MEDIUM)));
        }
        if (before.remainingMedium() > 0 && after.remainingMedium() == 0) {
            unlocked.add(new Reward.Unlock(Reward.UnlockType.HARD, null,
                problems.openUnsolved(userId, ProblemDifficulty.HARD)));
        }
        var open = before.openStages();
        for (var stage : after.stages()) {
            if (stage.open() && !stage.first()) {
                // Permanent, even if the curriculum or the threshold changes later.
                repository.unlockStage(userId, stage.id());
                if (!open.contains(stage.id())) {
                    unlocked.add(new Reward.Unlock(Reward.UnlockType.STAGE, stage.name(), null));
                }
            }
        }
        if (freeze) {
            unlocked.add(new Reward.Unlock(Reward.UnlockType.STREAK_FREEZE, null, null));
        }
        return unlocked;
    }

    private long value(UUID userId, GamificationRepository.Badge badge, int streak) {
        return switch (badge.ruleType()) {
            case "SOLVED_COUNT" -> repository.solved(userId);
            case "SOLVED_EASY" -> repository.solved(userId, "EASY");
            case "SOLVED_MEDIUM" -> repository.solved(userId, "MEDIUM");
            case "STREAK" -> streak;
            case "FIRST_TRY_SOLVED" -> repository.solvedOnFirstTry(userId);
            case "TOPIC_COMPLETED" -> repository.sectors(userId).stream()
                .filter(sector -> sector.solved() == sector.total()).count();
            default -> 0;
        };
    }

    private ProgressResponse.BadgeProgress progressOf(UUID userId, GamificationRepository.Badge badge, int streak) {
        long target = badge.threshold();
        long value;
        if (badge.earnedAt() != null) {
            value = target;
        } else if ("TOPIC_COMPLETED".equals(badge.ruleType()) && target == 1) {
            // One sector is enough, so the problems of the closest one say more than "0 of 1".
            var closest = repository.sectors(userId).stream()
                .max(Comparator.comparingDouble(sector -> (double) sector.solved() / sector.total()));
            target = closest.map(GamificationRepository.Sector::total).orElse(1);
            value = closest.map(GamificationRepository.Sector::solved).orElse(0);
        } else {
            value = Math.min(target, value(userId, badge, streak));
        }
        return new ProgressResponse.BadgeProgress(badge.code(), badge.name(), badge.description(), badge.earnedAt(),
            (int) value, (int) target);
    }
}
