package com.ttvz.kodeling.submissions;

import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.common.exception.ConflictException;
import com.ttvz.kodeling.common.exception.ResourceNotFoundException;
import com.ttvz.kodeling.common.exception.SubmissionLimitException;
import com.ttvz.kodeling.gamification.GamificationService;
import com.ttvz.kodeling.gamification.dto.Reward;
import com.ttvz.kodeling.problems.ProblemService;
import com.ttvz.kodeling.problems.dto.ProblemResponse.TestCase;
import com.ttvz.kodeling.settings.IntegerSetting;
import com.ttvz.kodeling.settings.SettingsReader;
import com.ttvz.kodeling.submissions.dto.CreateSubmissionRequest;
import com.ttvz.kodeling.submissions.dto.SubmissionPage;
import com.ttvz.kodeling.submissions.dto.SubmissionResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@Service
class SubmissionService {
    private static final Logger LOG = LoggerFactory.getLogger(SubmissionService.class);

    // Tied to the grader's queue of 10 (docs/design/grader.md, decision 11), so not admin settings.
    static final int IN_FLIGHT_PER_USER = 1;
    static final int IN_FLIGHT_TOTAL = 5;

    // PostgreSQL cannot store NUL or an unpaired surrogate, and user code can print both.
    private static final Pattern UNSTORABLE = Pattern.compile("[\\x00\\p{Cs}]");

    private final SubmissionRepository repository;
    private final ProblemService problems;
    private final SettingsReader settings;
    private final Grader grader;
    private final TaskExecutor executor;
    private final TransactionTemplate transaction;
    private final ObjectMapper mapper;
    private final GamificationService gamification;

    SubmissionService(SubmissionRepository repository, ProblemService problems, SettingsReader settings,
                      Grader grader, @Qualifier("applicationTaskExecutor") TaskExecutor executor,
                      PlatformTransactionManager transactions, ObjectMapper mapper,
                      GamificationService gamification) {
        this.repository = repository;
        this.problems = problems;
        this.settings = settings;
        this.grader = grader;
        this.executor = executor;
        this.transaction = new TransactionTemplate(transactions);
        this.mapper = mapper;
        this.gamification = gamification;
    }

    UUID create(UUID userId, CreateSubmissionRequest request) {
        String code = request.code();
        int maxBytes = settings.getInt(IntegerSetting.MAX_CODE_SIZE_BYTES);
        if (code.getBytes(StandardCharsets.UTF_8).length > maxBytes) {
            throw new BadRequestException("The code is larger than " + maxBytes + " bytes");
        }
        if (UNSTORABLE.matcher(code).find()) {
            throw new BadRequestException("The code contains a character that is not allowed");
        }
        if (UNSTORABLE.matcher(request.problemSlug()).find()) {
            throw new BadRequestException("The problem slug contains a character that is not allowed");
        }
        var target = problems.gradingTarget(userId, request.problemSlug());
        if (!target.language().equals(request.language())) {
            throw new BadRequestException("This problem is not solved in " + request.language());
        }
        List<TestCase> tests = target.tests();
        if (tests.isEmpty()) {
            throw new ConflictException("This problem has no tests");
        }

        // Committed before the grader is called, which can take minutes and must hold no connection.
        UUID id = transaction.execute(status -> {
            repository.lockAdmission(userId);
            repository.expireStale();
            checkLimits(userId);
            return repository.insert(userId, target.revisionId(), code, tests.size());
        });
        executor.execute(() -> grade(userId, id, code, tests));
        return id;
    }

    SubmissionResponse get(UUID userId, UUID id) {
        repository.expireStale();
        // The status is read first: final results are written in the same transaction as the final status.
        var header = repository.find(userId, id)
            .orElseThrow(() -> new ResourceNotFoundException("Submission not found"));
        // Only for a final status: a verdict saved between the two reads must not show up under RUNNING.
        var results = header.finishedAt() == null
            ? List.<SubmissionResponse.SubmissionTestResult>of() : repository.results(id);
        var compileError = header.status() == SubmissionStatus.COMPILE_ERROR && !results.isEmpty()
            ? results.getFirst().error() : null;
        return new SubmissionResponse(header.id(), header.problemSlug(), header.language(), header.status(),
            header.code(), header.submittedAt(), header.finishedAt(),
            new SubmissionResponse.SubmissionCounts(header.testsTotal(), header.testsPassed(),
                results.isEmpty() ? 0 : header.testsTotal() - header.testsPassed()),
            compileError, results,
            header.reward() == null ? null : mapper.readValue(header.reward(), Reward.class));
    }

    SubmissionPage list(UUID userId, String slug, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("page must be nonnegative and size must be between 1 and 100");
        }
        repository.expireStale();
        long total = repository.count(userId, slug);
        return new SubmissionPage(repository.list(userId, slug, size, (long) page * size), page, size, total,
            Math.ceilDiv(total, size));
    }

    private void checkLimits(UUID userId) {
        if (repository.inFlight(userId) >= IN_FLIGHT_PER_USER) {
            throw new SubmissionLimitException(HttpStatus.TOO_MANY_REQUESTS, 5,
                "A submission is already being graded");
        }
        repository.secondsUntilAllowed(userId, settings.getInt(IntegerSetting.SUBMISSIONS_PER_USER_PER_MINUTE))
            .ifPresent(seconds -> {
                throw new SubmissionLimitException(HttpStatus.TOO_MANY_REQUESTS, seconds,
                    "You have reached the submission limit, try again in " + seconds + " seconds");
            });
        if (repository.inFlight() >= IN_FLIGHT_TOTAL) {
            throw new SubmissionLimitException(HttpStatus.SERVICE_UNAVAILABLE, 30, "The grader is busy");
        }
    }

    private void grade(UUID userId, UUID id, String code, List<TestCase> tests) {
        try {
            if (!repository.markRunning(id)) {
                return;
            }
            var verdict = grader.grade(id, code, tests);
            transaction.executeWithoutResult(status -> save(userId, id, verdict));
        } catch (RuntimeException ex) {
            // The id and our own message only: never the code or its output.
            LOG.error("Could not grade submission {}: {}", id,
                ex instanceof Grader.GraderException ? ex.getMessage() : ex.getClass().getName());
            repository.finish(id, SubmissionStatus.INTERNAL_ERROR, 0);
        }
    }

    // The verdict and everything it earns commit together, so a solve is never counted twice.
    private void save(UUID userId, UUID id, Grader.Verdict verdict) {
        int passed = (int) verdict.tests().stream().filter(test -> test.status() == TestStatus.PASSED).count();
        var verdictStatus = statusOf(verdict);
        var before = verdictStatus == SubmissionStatus.ACCEPTED ? gamification.lock(userId) : null;
        if (!repository.finish(id, verdictStatus, passed)) {
            return;
        }
        for (var result : verdict.tests()) {
            var error = verdict.outcome() == Grader.Outcome.COMPILE_ERROR ? verdict.compileError() : result.error();
            var actual = result.actualOutput() == null ? null : mapper.writeValueAsString(clean(result.actualOutput()));
            var clean = new Grader.Result(result.index(), result.status(), null,
                (String) clean(result.stdout()), null, result.runtimeMs());
            repository.insertResult(id, clean, actual, error == null ? null : new Grader.Error(
                (String) clean(error.type()), (String) clean(error.message()), error.line()));
        }
        if (before != null) {
            var reward = gamification.award(before, id);
            if (reward != null) {
                repository.saveReward(id, mapper.writeValueAsString(reward));
            }
        }
    }

    // docs/design/states.md: the first test that was executed and did not pass decides.
    private static SubmissionStatus statusOf(Grader.Verdict verdict) {
        if (verdict.outcome() == Grader.Outcome.COMPILE_ERROR) {
            return SubmissionStatus.COMPILE_ERROR;
        }
        if (verdict.tests().stream().allMatch(test -> test.status() == TestStatus.PASSED)) {
            return SubmissionStatus.ACCEPTED;
        }
        return verdict.tests().stream()
            .sorted((a, b) -> Integer.compare(a.index(), b.index()))
            .map(Grader.Result::status)
            .filter(status -> status != TestStatus.PASSED && status != TestStatus.NOT_EXECUTED)
            .findFirst()
            .map(status -> SubmissionStatus.valueOf(status.name()))
            .orElse(SubmissionStatus.INTERNAL_ERROR);
    }

    private static Object clean(Object value) {
        if (value instanceof String text) {
            return UNSTORABLE.matcher(text).replaceAll("\uFFFD");
        }
        if (value instanceof List<?> list) {
            var cleaned = new ArrayList<>();
            list.forEach(item -> cleaned.add(clean(item)));
            return cleaned;
        }
        if (value instanceof Map<?, ?> map) {
            var cleaned = new LinkedHashMap<>();
            map.forEach((key, item) -> cleaned.put(clean(key), clean(item)));
            return cleaned;
        }
        return value;
    }
}
