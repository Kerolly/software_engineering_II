package com.ttvz.kodeling.problems;

import com.ttvz.kodeling.common.exception.ProblemLockedException;
import com.ttvz.kodeling.common.exception.ResourceNotFoundException;
import com.ttvz.kodeling.problems.dto.ProblemPage;
import com.ttvz.kodeling.problems.dto.ProblemResponse;
import com.ttvz.kodeling.settings.IntegerSetting;
import com.ttvz.kodeling.settings.SettingsReader;
import java.util.ArrayList;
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
        long remaining = remainingEasy(userId);
        var matches = repository.find(userId, query, remaining);
        var stages = new LinkedHashMap<ProblemReadRepository.Stage,
            LinkedHashMap<ProblemReadRepository.Sector, List<ProblemPage.Summary>>>();
        for (var row : matches.rows()) {
            var sectors = stages.computeIfAbsent(row.stage(), key -> new LinkedHashMap<>());
            var problems = sectors.computeIfAbsent(row.sector(), key -> new ArrayList<>());
            String message = row.locked() ? unlockMessage(remaining) : null;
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
        return new ProblemResponse(row.slug(), row.title(), row.stage().language(), row.difficulty(),
            row.baseXp(), row.tags(), row.solved(), row.locked(), null, content.statement(), content.starterCode(),
            repository.tests(row.revisionId()), content.hintCount());
    }

    /** What a submission is graded against; refuses a problem the user cannot open. */
    public GradingTarget gradingTarget(UUID userId, String slug) {
        var row = accessible(userId, slug);
        return new GradingTarget(row.revisionId(), row.stage().language(), repository.tests(row.revisionId()));
    }

    public record GradingTarget(UUID revisionId, String language, List<ProblemResponse.TestCase> tests) {
    }

    private ProblemReadRepository.Row accessible(UUID userId, String slug) {
        long remaining = remainingEasy(userId);
        var row = repository.findBySlug(userId, slug, remaining)
            .orElseThrow(() -> new ResourceNotFoundException("Problem not found"));
        if (row.locked()) {
            throw new ProblemLockedException(unlockMessage(remaining));
        }
        return row;
    }

    private long remainingEasy(UUID userId) {
        int required = settings.getInt(IntegerSetting.EASY_SOLVES_TO_UNLOCK_MEDIUM);
        return Math.max(0, required - repository.countSolvedEasy(userId));
    }

    private static String unlockMessage(long remaining) {
        return "Solve " + remaining + " more Easy " + (remaining == 1 ? "problem" : "problems") + " to unlock.";
    }
}
