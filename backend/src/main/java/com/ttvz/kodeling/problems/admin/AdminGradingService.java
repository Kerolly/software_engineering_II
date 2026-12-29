package com.ttvz.kodeling.problems.admin;

import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.common.exception.ConflictException;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.AdminProblemEditor;
import com.ttvz.kodeling.problems.admin.Grading.DryRunInput;
import com.ttvz.kodeling.problems.admin.Grading.GradeOutcome;
import com.ttvz.kodeling.problems.admin.Grading.GradeReport;
import com.ttvz.kodeling.problems.admin.Grading.GradeRequest;
import com.ttvz.kodeling.problems.admin.Grading.GradeTest;
import com.ttvz.kodeling.problems.admin.Grading.Snapshot;
import com.ttvz.kodeling.problems.admin.Grading.TestStatus;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
class AdminGradingService {
    private final AdminProblemReader reader;
    private final AdminProblemService problems;
    private final GraderClient grader;

    AdminGradingService(AdminProblemReader reader, AdminProblemService problems, GraderClient grader) {
        this.reader = reader;
        this.problems = problems;
        this.grader = grader;
    }

    GradeReport dryRun(UUID id, UUID admin, DryRunInput input) {
        Snapshot snapshot = reader.snapshot(id);
        String code = input.code() == null ? snapshot.editor().referenceSolution() : input.code();
        return evaluate(admin, snapshot, code, false);
    }

    AdminProblemEditor publish(UUID id, UUID admin) {
        Snapshot snapshot = reader.snapshot(id);
        if (!snapshot.editor().problem().hasDraft()) {
            throw new ConflictException("There is no draft to publish");
        }
        var report = evaluate(admin, snapshot, snapshot.editor().referenceSolution(), true);
        var failed = report.tests().stream().filter(test -> test.status() != TestStatus.PASSED).toList();
        if (report.outcome() != GradeOutcome.COMPLETED || !failed.isEmpty()) {
            var failure = new GradeFailure(HttpStatus.CONFLICT, "reference-check-failed",
                "The saved reference solution did not pass all tests");
            failure.problem.setProperty("report", report);
            throw failure;
        }
        var slowest = report.tests().stream()
            .max(java.util.Comparator.comparingLong(Grading.GradeTestResult::runtimeMs))
            .orElseThrow();
        if (slowest.runtimeMs() > 500) {
            throw new ConflictException("Reference solution exceeded 500 ms on test " + slowest.index());
        }
        return problems.promote(snapshot);
    }

    // Snapshot, admission and promotion are short transactions. No DB lock spans the HTTP call.
    private GradeReport evaluate(UUID admin, Snapshot snapshot, String code, boolean publish) {
        if (!"PYTHON".equals(snapshot.language())) {
            throw new GradeFailure(HttpStatus.CONFLICT, "unsupported-grader-language",
                "No grader supports the selected language: " + snapshot.language());
        }
        var editor = snapshot.editor();
        var errors = new ArrayList<String>();
        if (publish) {
            if (blank(editor.problem().title())) {
                errors.add("title must not be blank");
            }
            if (blank(editor.problem().slug()) || !editor.problem().slug().matches("[a-z0-9]+(-[a-z0-9]+)*")) {
                errors.add("slug must be lowercase kebab-case");
            }
            if (blank(editor.statementMarkdown())) {
                errors.add("statementMarkdown must not be blank");
            }
            if (editor.hints().isEmpty() || editor.hints().size() > 3 || editor.hints().stream()
                .anyMatch(AdminGradingService::blank)) {
                errors.add("provide one to three non-blank hints");
            }
        }
        if (blank(code)) {
            errors.add("provide non-blank code or save a reference solution");
        } else if (code.getBytes(StandardCharsets.UTF_8).length > 16384) {
            throw new BadRequestException("Code exceeds the 16 KiB grader limit");
        }
        int minimum = publish ? 3 : 1;
        if (editor.testCases().size() < minimum || editor.testCases().size() > 50) {
            errors.add("provide between " + minimum + " and 50 tests");
        }
        var tests = new ArrayList<GradeTest>();
        for (int i = 0; i < editor.testCases().size(); i++) {
            var test = editor.testCases().get(i);
            int index = snapshot.positions().get(i);
            // An explicit JSON null is a Jackson NullNode; Java null means SQL NULL (unfinished).
            if (test.args() == null || test.expected() == null) {
                errors.add("test " + index + " needs arguments and an expected value");
            }
            if (publish && blank(test.description())) {
                errors.add("test " + index + " needs a description");
            }
            tests.add(new GradeTest(index, test.args(), test.expected()));
        }
        if (!errors.isEmpty()) {
            var failure = new GradeFailure(HttpStatus.CONFLICT, "incomplete-problem", String.join(". ", errors));
            failure.problem.setProperty("checks", List.copyOf(errors));
            throw failure;
        }
        problems.admitEvaluation(admin);
        return grader.grade(new GradeRequest(UUID.randomUUID(), snapshot.language(), "solve", code, tests));
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }
}
