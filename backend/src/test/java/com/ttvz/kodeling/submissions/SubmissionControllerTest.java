package com.ttvz.kodeling.submissions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.ttvz.kodeling.problems.dto.ProblemResponse.TestCase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

// Not @Transactional: the service commits before grading, so the rows are deleted afterwards.
@SpringBootTest(properties = "FIREBASE_PROJECT_ID=demo-kodeling")
class SubmissionControllerTest {
    private static final String PATH = "/api/v1/submissions";

    @MockitoBean
    private Grader grader;

    @MockitoBean(name = "applicationTaskExecutor")
    private ThreadPoolTaskExecutor executor;

    private final JdbcTemplate db;
    private final MockMvc mvc;
    private final ObjectMapper mapper;
    private final String subject = UUID.randomUUID().toString();
    private final List<Runnable> queued = new ArrayList<>();
    private UUID user;
    private UUID stage;
    private UUID sector;
    private UUID revision;
    private String perMinute;

    @Autowired
    SubmissionControllerTest(JdbcTemplate db, WebApplicationContext context, ObjectMapper mapper) {
        this.db = db;
        this.mapper = mapper;
        this.mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @BeforeEach
    void createProblem() {
        perMinute = db.queryForObject("SELECT value FROM app_settings WHERE key = 'submissionsPerUserPerMinute'",
            String.class);
        db.update("UPDATE app_settings SET value = '5' WHERE key = 'submissionsPerUserPerMinute'");
        user = user(subject);
        stage = id("INSERT INTO stages (language_id, name, position, status) "
            + "SELECT id, 'Submissions', 900, 'LIVE' FROM languages WHERE code = 'PYTHON' RETURNING id");
        sector = id("INSERT INTO sectors (stage_id, name, position) VALUES (?, 'S', 1) RETURNING id", stage);
        revision = problem(1, "double", "EASY", "PUBLISHED");
        test(revision, 1, "[2]", "4");
        test(revision, 2, "[0]", "0");
        gradeImmediately();
    }

    @AfterEach
    void deleteEverything() {
        for (String table : new String[]{"xp_events", "user_badges", "activity_days", "user_streaks"}) {
            db.update("DELETE FROM " + table
                + " WHERE user_id IN (SELECT id FROM users WHERE email = 'submitter@example.test')");
        }
        var revisions = db.queryForList("SELECT r.id FROM problem_revisions r JOIN problems p ON p.id = r.problem_id "
            + "WHERE p.sector_id = ?", UUID.class, sector);
        for (UUID of : revisions) {
            db.update("DELETE FROM test_results WHERE problem_revision_id = ?", of);
            db.update("DELETE FROM submissions WHERE problem_revision_id = ?", of);
            db.update("DELETE FROM test_cases WHERE problem_revision_id = ?", of);
            db.update("DELETE FROM problem_revisions WHERE id = ?", of);
        }
        db.update("DELETE FROM problems WHERE sector_id = ?", sector);
        db.update("DELETE FROM sectors WHERE id = ?", sector);
        db.update("DELETE FROM stages WHERE id = ?", stage);
        db.update("DELETE FROM users WHERE email = 'submitter@example.test'");
        db.update("UPDATE app_settings SET value = ? WHERE key = 'submissionsPerUserPerMinute'", perMinute);
    }

    @Test
    void storesAnAcceptedSolutionWithEveryTestResult() throws Exception {
        verdict(passed(1, 4), passed(2, 0));

        var response = submit("double", "def solve(a): return a * 2")
            .andExpect(status().isAccepted())
            .andExpect(header().string("Location", startsWith(PATH + "/")))
            .andExpect(jsonPath("$.status").value("PENDING"));

        fetch(idOf(response)).andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACCEPTED"))
            .andExpect(jsonPath("$.problemSlug").value("double"))
            .andExpect(jsonPath("$.summary.total").value(2))
            .andExpect(jsonPath("$.summary.passed").value(2))
            .andExpect(jsonPath("$.summary.failed").value(0))
            .andExpect(jsonPath("$.compileError").doesNotExist())
            .andExpect(jsonPath("$.results", hasSize(2)))
            .andExpect(jsonPath("$.results[0].input[0]").value(2))
            .andExpect(jsonPath("$.results[0].expectedOutput").value(4))
            .andExpect(jsonPath("$.results[0].actualOutput").value(4));
    }

    @Test
    void keepsCharactersOutsideTheBasicPlane() throws Exception {
        verdict(new Grader.Result(1, TestStatus.PASSED, 4, "\uD83D\uDE80", null, 1), passed(2, 0));

        var id = idOf(submit("double", "print('\uD83D\uDE80')"));

        fetch(id).andExpect(jsonPath("$.status").value("ACCEPTED"))
            .andExpect(jsonPath("$.code").value("print('\uD83D\uDE80')"))
            .andExpect(jsonPath("$.results[0].stdout").value("\uD83D\uDE80"));
    }

    @Test
    void storesAWrongSolutionAsFailedWithWhereAndWhy() throws Exception {
        verdict(passed(1, 4), new Grader.Result(2, TestStatus.RUNTIME_ERROR, null, "a\u0000b",
            new Grader.Error("IndexError", "out\u0000of range", 2), 3));

        var id = idOf(submit("double", "def solve(a): return a"));

        fetch(id).andExpect(jsonPath("$.status").value("RUNTIME_ERROR"))
            .andExpect(jsonPath("$.summary.passed").value(1))
            .andExpect(jsonPath("$.summary.failed").value(1))
            .andExpect(jsonPath("$.results[1].stdout").value("a\uFFFDb"))
            .andExpect(jsonPath("$.results[1].error.type").value("IndexError"))
            .andExpect(jsonPath("$.results[1].error.line").value(2));
    }

    @Test
    void reportsACompileErrorOnce() throws Exception {
        var error = new Grader.Error("SyntaxError", "invalid syntax", 1);
        when(grader.grade(any(), any(), any())).thenAnswer(call -> new Grader.Verdict(
            call.getArgument(0).toString(), Grader.Outcome.COMPILE_ERROR, error,
            List.of(notExecuted(1), notExecuted(2))));

        var id = idOf(submit("double", "def solve(:"));

        fetch(id).andExpect(jsonPath("$.status").value("COMPILE_ERROR"))
            .andExpect(jsonPath("$.compileError.type").value("SyntaxError"))
            .andExpect(jsonPath("$.compileError.line").value(1));
    }

    @Test
    void aGraderThatIsDownGivesInternalErrorAndNoTestResults() throws Exception {
        when(grader.grade(any(), any(), any())).thenThrow(new Grader.GraderException("down"));

        var id = idOf(submit("double", "x = 1"));

        fetch(id).andExpect(jsonPath("$.status").value("INTERNAL_ERROR"))
            .andExpect(jsonPath("$.results", hasSize(0)))
            .andExpect(jsonPath("$.summary.failed").value(0));
    }

    @Test
    void refusesLockedUnpublishedAndTooLongSubmissionsBeforeStoringThem() throws Exception {
        problem(2, "locked", "MEDIUM", "PUBLISHED");
        problem(3, "hidden", "EASY", "DRAFT");

        submit("locked", "x = 1").andExpect(status().isForbidden())
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/problem-locked"));
        submit("hidden", "x = 1").andExpect(status().isNotFound());
        submit("double", "é".repeat(4097)).andExpect(status().isBadRequest());
        submit("double", "x = 1\u0000").andExpect(status().isBadRequest());
        submit("double", "   ").andExpect(status().isBadRequest());
        send(Map.of("problemSlug", "double", "language", "JAVA", "code", "x")).andExpect(status().isBadRequest());

        assertThat(submissions()).isZero();
        verifyNoInteractions(grader);
    }

    @Test
    void answers400ToANulCharacterInTheSlug() throws Exception {
        submit("a\0b", "x = 1").andExpect(status().isBadRequest());
        mvc.perform(get(PATH).param("problemSlug", "a\0b").with(token(subject))).andExpect(status().isBadRequest());
    }

    @Test
    void allowsOneSubmissionInFlightPerUserAndFiveInTotal() throws Exception {
        holdGrading();
        submit("double", "x = 1").andExpect(status().isAccepted());
        submit("double", "x = 2").andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "5"))
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/rate-limited"));

        for (int i = 0; i < 4; i++) {
            submit(another(), "double", "x = 1").andExpect(status().isAccepted());
        }
        submit(another(), "double", "x = 1").andExpect(status().isServiceUnavailable())
            .andExpect(header().string("Retry-After", "30"))
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/grader-busy"));
    }

    @Test
    void limitsSubmissionsPerMinuteFromTheSettings() throws Exception {
        db.update("UPDATE app_settings SET value = '2' WHERE key = 'submissionsPerUserPerMinute'");
        verdict(passed(1, 4), passed(2, 0));

        submit("double", "x = 1").andExpect(status().isAccepted());
        submit("double", "x = 1").andExpect(status().isAccepted());
        var refused = submit("double", "x = 1").andExpect(status().isTooManyRequests())
            .andReturn().getResponse();

        assertThat(Integer.parseInt(refused.getHeader("Retry-After"))).isBetween(1, 60);
        assertThat(submissions()).isEqualTo(2);
    }

    @Test
    void admitsOnlyOneOfTwoConcurrentSubmissions() throws Exception {
        holdGrading();
        var start = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(2)) {
            var requests = List.of(threads.submit(() -> statusAfter(start)), threads.submit(() -> statusAfter(start)));
            start.countDown();
            assertThat(List.of(requests.get(0).get(), requests.get(1).get())).containsExactlyInAnyOrder(202, 429);
        }
    }

    @Test
    void expiresALostSubmissionAndIgnoresItsLateVerdict() throws Exception {
        holdGrading();
        var id = idOf(submit("double", "x = 1"));
        db.update("UPDATE submissions SET submitted_at = now() - INTERVAL '6 minutes' WHERE id = ?::uuid", id);

        fetch(id).andExpect(jsonPath("$.status").value("INTERNAL_ERROR"));
        verdict(passed(1, 4), passed(2, 0));
        queued.getFirst().run();

        fetch(id).andExpect(jsonPath("$.status").value("INTERNAL_ERROR")).andExpect(jsonPath("$.results", hasSize(0)));
        verifyNoInteractions(grader);
    }

    @Test
    void showsSubmissionsOnlyToTheirOwnerNewestFirst() throws Exception {
        verdict(passed(1, 4), passed(2, 0));
        idOf(submit("double", "x = 1"));
        var latest = idOf(submit("double", "x = 2"));
        var stranger = another();

        mvc.perform(get(PATH + "?problemSlug=double&size=1").with(token(subject))).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalItems").value(2)).andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.items", hasSize(1))).andExpect(jsonPath("$.items[0].id").value(latest));
        mvc.perform(get(PATH + "?problemSlug=double").with(token(stranger))).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get(PATH + "/" + latest).with(token(stranger))).andExpect(status().isNotFound());
        mvc.perform(get(PATH + "?problemSlug=missing").with(token(subject))).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get(PATH + "?problemSlug=double&size=101").with(token(subject)))
            .andExpect(status().isBadRequest());
        mvc.perform(get(PATH + "/" + latest)).andExpect(status().isUnauthorized());
    }

    private void gradeImmediately() {
        doAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            return null;
        }).when(executor).execute(any(Runnable.class));
    }

    private void holdGrading() {
        doAnswer(call -> queued.add(call.getArgument(0))).when(executor).execute(any(Runnable.class));
    }

    private void verdict(Grader.Result... results) {
        when(grader.grade(any(), any(), eq(List.of(
            new TestCase(1, List.of(2), 4, null), new TestCase(2, List.of(0), 0, null)))))
            .thenAnswer(call -> new Grader.Verdict(call.getArgument(0).toString(), Grader.Outcome.COMPLETED, null,
                List.of(results)));
    }

    private static Grader.Result passed(int index, int output) {
        return new Grader.Result(index, TestStatus.PASSED, output, "", null, 1);
    }

    private static Grader.Result notExecuted(int index) {
        return new Grader.Result(index, TestStatus.NOT_EXECUTED, null, "", null, 0);
    }

    private ResultActions submit(String slug, String code) throws Exception {
        return submit(subject, slug, code);
    }

    private ResultActions submit(String who, String slug, String code) throws Exception {
        return send(who, Map.of("problemSlug", slug, "language", "PYTHON", "code", code));
    }

    private ResultActions send(Map<String, String> body) throws Exception {
        return send(subject, body);
    }

    private ResultActions send(String who, Map<String, String> body) throws Exception {
        return mvc.perform(post(PATH).with(token(who)).contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(body)));
    }

    private int statusAfter(CountDownLatch start) throws Exception {
        start.await();
        return submit("double", "x = 1").andReturn().getResponse().getStatus();
    }

    private ResultActions fetch(String id) throws Exception {
        return mvc.perform(get(PATH + "/" + id).with(token(subject)));
    }

    private static String idOf(ResultActions response) throws Exception {
        return JsonPath.read(response.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString(),
            "$.id");
    }

    private static RequestPostProcessor token(String who) {
        return jwt().jwt(value -> value.subject(who));
    }

    private long submissions() {
        return db.queryForObject("SELECT count(*) FROM submissions WHERE user_id = ?", Long.class, user);
    }

    private String another() {
        String other = UUID.randomUUID().toString();
        user(other);
        return other;
    }

    private UUID user(String authSubject) {
        return id("INSERT INTO users (auth_subject, email, display_name) "
            + "VALUES (?, 'submitter@example.test', 'Submitter') RETURNING id", authSubject);
    }

    private UUID problem(int position, String slug, String difficulty, String state) {
        UUID problem = id("INSERT INTO problems (sector_id, position, slug, status) VALUES (?, ?, ?, ?) RETURNING id",
            sector, position, slug, state);
        return id("INSERT INTO problem_revisions (problem_id, revision_number, status, title, difficulty, "
            + "published_at) VALUES (?, 1, 'PUBLISHED', 'T', ?, now()) RETURNING id", problem, difficulty);
    }

    private void test(UUID of, int position, String args, String expected) {
        db.update("INSERT INTO test_cases (problem_revision_id, position, args, expected) "
            + "VALUES (?, ?, ?::jsonb, ?::jsonb)", of, position, args, expected);
    }

    private UUID id(String sql, Object... args) {
        return db.queryForObject(sql, UUID.class, args);
    }
}
