package com.ttvz.kodeling.problems;

import com.ttvz.kodeling.common.exception.ConflictException;
import com.ttvz.kodeling.common.exception.ProblemLockedException;
import com.ttvz.kodeling.common.exception.ResourceNotFoundException;
import com.ttvz.kodeling.problems.dto.HintResponse;
import com.ttvz.kodeling.problems.dto.ProblemPage;
import com.ttvz.kodeling.problems.dto.ProblemResponse;
import com.ttvz.kodeling.settings.IntegerSetting;
import com.ttvz.kodeling.settings.SettingsReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ProblemService {
    private final ProblemReadRepository repository;

    private final SettingsReader settings;

    ProblemService(ProblemReadRepository repository, SettingsReader settings) {
        this.repository = repository;
        this.settings = settings;
    }

    // The total, page and unlock state must describe the same database snapshot.
    public ProblemPage list(UUID userId, ProblemListQuery query) {
        var access = access(userId);
        var matches = repository.find(userId, query, access);
        var stages = new LinkedHashMap<ProblemReadRepository.Stage,
            LinkedHashMap<ProblemReadRepository.Sector, List<ProblemPage.Summary>>>();
        for (var row : matches.rows()) {
            var sectors = stages.computeIfAbsent(row.stage(), key -> new LinkedHashMap<>());
            var problems = sectors.computeIfAbsent(row.sector(), key -> new ArrayList<>());
            String message = row.locked() ? access.message(row.stage().id(), row.difficulty()) : null;
            problems.add(new ProblemPage.Summary(row.slug(), row.title(), row.position(), row.difficulty(),
                row.baseXp(), row.tags(), row.solved(), row.locked(), message));
        }
        var items = new ArrayList<ProblemPage.Stage>();
        stages.forEach((stage, sectors) -> {
            var children = new ArrayList<ProblemPage.Sector>();
            sectors.forEach((sector, problems) -> children.add(
                new ProblemPage.Sector(sector.id(), sector.name(), sector.position(), problems)));
            items.add(new ProblemPage.Stage(stage.id(), stage.name(), stage.position(), stage.language(), children));
        });
        return new ProblemPage(items, query.page(), query.size(), matches.total(),
            Math.ceilDiv(matches.total(), query.size()));
    }

    public ProblemResponse get(UUID userId, String slug) {
        var row = accessible(userId, slug);
        var content = repository.content(row.revisionId());
        int revealed = Math.min(content.hintCount(), repository.revealedHints(userId, row.revisionId()));
        Integer xpAfterNextHint = row.solved() || revealed >= content.hintCount()
            ? null : xpWithHints(row, revealed + 1);
        return new ProblemResponse(row.slug(), row.title(), row.stage().language(), row.difficulty(),
            row.baseXp(), row.tags(), row.solved(), row.locked(), null, content.statement(), content.starterCode(),
            repository.tests(row.revisionId()), content.hintCount(), revealed, xpAfterNextHint);
    }

    /** Recorded before the text is returned, so a hint cannot be read for free. */
    @Transactional
    public HintResponse revealHint(UUID userId, String slug, int position) {
        var row = accessible(userId, slug);
        String text = repository.hint(row.revisionId(), position)
            .orElseThrow(() -> new ResourceNotFoundException("Hint not found"));
        if (repository.revealedHints(userId, row.revisionId()) < position - 1) {
            throw new ConflictException("Reveal the earlier hints first");
        }
        repository.reveal(userId, row.revisionId(), position);
        int xp = row.solved() ? 0 : xpWithHints(row, repository.revealedHints(userId, row.revisionId()));
        return new HintResponse(position, text, xp);
    }

    /** Problems of this difficulty that the user can open and has not solved. */
    public long openUnsolved(UUID userId, ProblemDifficulty difficulty) {
        return repository.find(userId, new ProblemListQuery(null, null, difficulty, null, null, false, false, 0, 1,
            "position,asc"), access(userId)).total();
    }

    public Access access(UUID userId) {
        int percent = settings.getInt(IntegerSetting.PREVIOUS_STAGE_SOLVED_PERCENT);
        var stages = new ArrayList<Access.Stage>();
        // The nearest earlier stage of the same language that has problems.
        var previous = new HashMap<UUID, Access.Stage>();
        var counts = new HashMap<UUID, ProblemReadRepository.StageProgress>();
        for (var stage : repository.stages(userId)) {
            var before = previous.get(stage.languageId());
            long missing = 0;
            boolean open = before == null || stage.recorded();
            if (!open) {
                var count = counts.get(before.id());
                missing = Math.max(0, Math.ceilDiv(count.total() * percent, 100) - count.solved());
                open = before.open() && missing == 0;
            }
            var state = new Access.Stage(stage.id(), stage.name(), open, before == null,
                before == null ? null : before.name(), missing);
            stages.add(state);
            if (stage.total() > 0) {
                previous.put(stage.languageId(), state);
                counts.put(stage.id(), stage);
            }
        }
        return new Access(remaining(userId, IntegerSetting.EASY_SOLVES_TO_UNLOCK_MEDIUM, ProblemDifficulty.EASY),
            remaining(userId, IntegerSetting.MEDIUM_SOLVES_TO_UNLOCK_HARD, ProblemDifficulty.MEDIUM), stages);
    }

    private int xpWithHints(ProblemReadRepository.Row row, int hints) {
        return Scoring.xp(row.baseXp(), hints, settings.getInt(IntegerSetting.HINT_XP_PENALTY_PERCENT));
    }

    /** What a submission is graded against; refuses a problem the user cannot open. */
    public GradingTarget gradingTarget(UUID userId, String slug) {
        var row = accessible(userId, slug);
        return new GradingTarget(row.revisionId(), row.stage().language(), repository.tests(row.revisionId()));
    }

    public record GradingTarget(UUID revisionId, String language, List<ProblemResponse.TestCase> tests) {
    }

    private ProblemReadRepository.Row accessible(UUID userId, String slug) {
        var access = access(userId);
        var row = repository.findBySlug(userId, slug, access)
            .orElseThrow(() -> new ResourceNotFoundException("Problem not found"));
        if (row.locked()) {
            throw new ProblemLockedException(access.message(row.stage().id(), row.difficulty()));
        }
        return row;
    }

    private long remaining(UUID userId, IntegerSetting setting, ProblemDifficulty difficulty) {
        return Math.max(0, settings.getInt(setting) - repository.countSolved(userId, difficulty));
    }
}
