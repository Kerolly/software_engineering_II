package com.ttvz.kodeling.problems.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {"FIREBASE_PROJECT_ID=demo-kodeling", "kodeling.grader.timeout-ms=1800"})
class AdminPublicationTest {
    private static final String PATH = "/api/v1/admin/problems";
    private static final String PUBLIC = "/api/v1/problems";
    private static final String REFERENCE = "def solve(x): return x";
    private static final String TESTS = """
        [{"args":[1],"expected":1,"description":"one"},{"args":[2],"expected":2,"description":"two"},
         {"args":[null],"expected":null,"description":"null"}]
        """;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpServer SERVER = startServer();
    private static final AtomicInteger CALLS = new AtomicInteger();
    private static volatile JsonNode received;
    private static volatile String mode;
    private static volatile CountDownLatch grading;
    private static volatile CountDownLatch resume;
    private final String admin = UUID.randomUUID().toString();
    private final String learner = UUID.randomUUID().toString();
    private final MockMvc mvc;
    private final JdbcTemplate db;
    private UUID stage;
    private UUID sector;
    private UUID user;
    private String path;

    @Autowired
    AdminPublicationTest(JdbcTemplate db, WebApplicationContext context) {
        this.db = db;
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static HttpServer startServer() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/grade", AdminPublicationTest::reply);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @DynamicPropertySource
    static void grader(DynamicPropertyRegistry props) {
        props.add("GRADER_URL", () -> "http://127.0.0.1:" + SERVER.getAddress().getPort());
        props.add("GRADER_SHARED_SECRET", () -> "test-only-service-credential");
    }

    @AfterAll
    static void stopServer() {
        SERVER.stop(0);
    }

    private static void reply(HttpExchange exchange) throws IOException {
        try (exchange) {
            CALLS.incrementAndGet();
            if (!"HTTP/1.1".equals(exchange.getProtocol()) || exchange.getRequestHeaders().containsKey("Upgrade")) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            if (!"POST".equals(exchange.getRequestMethod())
                || !"Bearer test-only-service-credential".equals(exchange.getRequestHeaders().getFirst("Authorization"))
                || !"application/json".equals(exchange.getRequestHeaders().getFirst("Content-Type"))) {
                exchange.sendResponseHeaders(401, -1);
                return;
            }
            received = JSON.readTree(exchange.getRequestBody());
            String behavior = mode;
            if ("cut-off".equals(behavior)) {
                exchange.sendResponseHeaders(200, 100);
                exchange.getResponseBody().write('{');
                exchange.getResponseBody().flush();
                return;
            }
            if ("busy".equals(behavior)) {
                exchange.getResponseHeaders().set("Retry-After", "0");
                exchange.sendResponseHeaders(503, -1);
                return;
            }
            if ("wait".equals(behavior) || "timeout".equals(behavior)) {
                var release = resume;
                grading.countDown();
                try {
                    release.await(6, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            var results = new ArrayList<String>();
            for (var test : received.path("tests")) {
                int index = test.get("index").asInt();
                String verdict = "wrong".equals(behavior) && index == 2 ? "WRONG_ANSWER" : "PASSED";
                results.add("""
                    {"index":%d,"status":"%s","actualOutput":null,"stdout":"","error":null,"runtimeMs":1}
                    """.formatted(index, verdict));
            }
            String requestId = "invalid".equals(behavior) ? UUID.randomUUID().toString()
                : received.get("requestId").stringValue();
            String report = """
                {"requestId":"%s","outcome":"COMPLETED","compileError":null,"tests":[%s],
                 "runtime":{"deno":"test","pyodide":"test","python":"test"}}
                """.formatted(requestId, String.join(",", results.reversed()));
            byte[] body = report.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
    }

    @BeforeEach
    void setup() throws Exception {
        mode = "pass";
        CALLS.set(0);
        grading = new CountDownLatch(1);
        resume = new CountDownLatch(1);
        db.update("INSERT INTO users (auth_subject,email,display_name,role) VALUES (?, 'a@test', 'Admin','ADMIN')",
            admin);
        user = id("INSERT INTO users (auth_subject,email,display_name) VALUES (?, 'u@test','User') RETURNING id",
            learner);
        stage = id("""
            INSERT INTO stages(language_id, position, name, status)
            SELECT id, 1, 'Visible', 'LIVE' FROM languages WHERE code = 'PYTHON' RETURNING id
            """);
        sector = resource(admin(post("/api/v1/admin/stages/" + stage + "/sectors"), "{\"name\":\"Sector\"}"), "$.id");
        path = create("mission");
    }

    private String create(String slug) throws Exception {
        String body = """
            {"sectorId":"%s","slug":"%s","title":"Mission","statementMarkdown":"Return x","hints":["Read x"],
             "referenceSolution":"%s","starterCode":"def solve(x): pass","testCases":%s}
            """.formatted(sector, slug, REFERENCE, TESTS);
        return PATH + "/" + resource(admin(post(PATH), body), "$.problem.id");
    }

    @AfterEach
    void cleanup() {
        resume.countDown();
        db.update("DELETE FROM test_results WHERE submission_id IN (SELECT id FROM submissions WHERE user_id = ?)",
            user);
        db.update("DELETE FROM submissions WHERE user_id = ?", user);
        String revisions = "SELECT r.id FROM problem_revisions r JOIN problems p ON p.id = r.problem_id "
            + "WHERE p.sector_id IN (SELECT id FROM sectors WHERE stage_id = ?)";
        for (String table : List.of("test_cases", "hints", "problem_tags", "problem_draft_placements")) {
            db.update("DELETE FROM " + table + " WHERE problem_revision_id IN (" + revisions + ")", stage);
        }
        db.update("DELETE FROM problem_revisions WHERE id IN (" + revisions + ")", stage);
        db.update("DELETE FROM problems WHERE sector_id IN (SELECT id FROM sectors WHERE stage_id = ?)", stage);
        db.update("DELETE FROM sectors WHERE stage_id = ?", stage);
        db.update("DELETE FROM stages WHERE id = ?", stage);
        db.update("DELETE FROM languages WHERE code = ?", admin);
        db.update("DELETE FROM admin_dry_runs WHERE admin_id IN (SELECT id FROM users WHERE auth_subject = ?)", admin);
        db.update("DELETE FROM users WHERE auth_subject IN (?, ?)", admin, learner);
    }

    @Test
    void dryRunsCustomAndSavedCodeThenPublishesOnlyAfterAFreshSuccessfulGrade() throws Exception {
        admin(post(path + "/dry-run"), "{\"code\":\"custom\"}").andExpect(status().isOk())
            .andExpect(jsonPath("$.tests[0].index").value(1));
        assertThat(received.path("code").stringValue()).isEqualTo("custom");
        admin(post(path + "/dry-run"), "{}").andExpect(status().isOk());
        assertThat(received.path("code").stringValue()).isEqualTo(REFERENCE);
        assertThat(received.path("entryPoint").stringValue()).isEqualTo("solve");
        assertThat(received.path("language").stringValue()).isEqualTo("PYTHON");
        assertThat(received.path("tests").get(2).get("expected").isNull()).isTrue();
        for (String table : List.of("submissions", "test_results", "xp_events")) {
            assertThat(db.queryForObject("SELECT count(*) FROM " + table, Integer.class)).isZero();
        }
        assertThat(db.queryForObject("SELECT xp FROM users WHERE id = ?", Integer.class, user)).isZero();
        mode = "wrong";
        publish().andExpect(status().isConflict())
            .andExpect(jsonPath("$.report.tests[1].status").value("WRONG_ANSWER"));
        student("/mission").andExpect(status().isNotFound());
        mode = "pass";
        publish().andExpect(status().isOk()).andExpect(jsonPath("$.problem.hasDraft").value(false));
        assertThat(CALLS.get()).isEqualTo(4);
        student("").andExpect(jsonPath("$.items[0].sectors[0].problems[0].slug").value("mission"));
        student("/mission").andExpect(status().isOk()).andExpect(jsonPath("$.referenceSolution").doesNotExist())
            .andExpect(content().string(not(containsString(REFERENCE))));
    }

    @Test
    void editorNeverRepostsAfterTheGraderStartsItsAnswer() throws Exception {
        mode = "cut-off";
        admin(post(path + "/dry-run"), "{}").andExpect(status().isServiceUnavailable());
        assertThat(CALLS.get()).isEqualTo(1);
        publish().andExpect(status().isServiceUnavailable());
        assertThat(CALLS.get()).isEqualTo(2);
    }

    @Test
    void deniesBothEndpointsBeforeAnyGradingOrDatabaseMutation() throws Exception {
        String before = databaseState();
        for (String suffix : List.of("/dry-run", "/publish")) {
            var request = post(path + suffix).contentType(MediaType.APPLICATION_JSON).content("{}");
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.with(jwt().jwt(t -> t.subject(learner)))).andExpect(status().isForbidden());
        }
        assertThat(CALLS.get()).isZero();
        assertThat(databaseState()).isEqualTo(before);
        assertThat(db.queryForObject("SELECT count(*) FROM admin_dry_runs", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT count(*) FROM problem_revisions WHERE status = 'PUBLISHED'",
            Integer.class)).isZero();
        student("/mission").andExpect(status().isNotFound());
    }

    private String databaseState() {
        return db.queryForObject("""
            SELECT row_to_json(p)::text || row_to_json(r)::text FROM problems p
            JOIN problem_revisions r ON r.problem_id = p.id WHERE p.sector_id = ?
            """, String.class, sector);
    }

    @Test
    void dryRunAndPublicationShareThePersistentAttemptAllowance() throws Exception {
        db.update("""
            INSERT INTO admin_dry_runs(admin_id)
            SELECT u.id FROM users u CROSS JOIN generate_series(1, coalesce(
                (SELECT value::int FROM app_settings WHERE key = 'submissionsPerUserPerMinute'), 5)) AS n
            WHERE u.auth_subject = ?
            """, admin);
        admin(post(path + "/dry-run"), "{}").andExpect(status().isTooManyRequests())
            .andExpect(result -> assertThat(result.getResponse().getHeader("Retry-After")).isEqualTo("60"));
        publish().andExpect(status().isTooManyRequests());
        assertThat(CALLS.get()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"title\":\" \"}", "{\"slug\":null}", "{\"statementMarkdown\":\"\"}",
        "{\"referenceSolution\":null}", "{\"hints\":[]}", "{\"hints\":[\" \"]}",
        "{\"testCases\":[{\"args\":[],\"expected\":1},{\"args\":[],\"expected\":1}]}",
        "{\"testCases\":[{},{},{}]}"})
    void rejectsIncompleteChecklistBeforeGrading(String changes) throws Exception {
        admin(patch(path), changes).andExpect(status().isOk());
        publish().andExpect(status().isConflict()).andExpect(jsonPath("$.checks").isArray());
        assertThat(CALLS.get()).isZero();
    }

    @Test
    void checksStructuralAndEditorialBoundariesIndependently() throws Exception {
        admin(patch(path), "{\"slug\":\"BAD slug\"}").andExpect(status().isBadRequest());
        admin(patch(path), "{\"hints\":[\"a\",\"b\",\"c\",\"d\"]}").andExpect(status().isBadRequest());
        admin(patch(path), "{\"testCases\":" + TESTS.replace("\"one\"", "\" \"") + "}").andExpect(status().isOk());
        publish().andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(containsString("description")));
        admin(patch(path), "{\"testCases\":" + TESTS.replace("\"args\":[1],", "") + "}").andExpect(status().isOk());
        publish().andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(containsString("arguments")));
        admin(patch(path), "{\"testCases\":" + TESTS.replace("\"expected\":1,", "") + "}").andExpect(status().isOk());
        publish().andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value(containsString("expected")));
        admin(patch(path), "{\"hints\":[],\"testCases\":[{\"args\":[],\"expected\":null}]}").andExpect(status().isOk());
        admin(post(path + "/dry-run"), "{}").andExpect(status().isOk());
        admin(patch(path), "{\"hints\":[\"a\",\"b\",\"c\"],\"testCases\":" + TESTS + "}").andExpect(status().isOk());
        publish().andExpect(status().isOk());
    }

    @Test
    void unsupportedLanguageAndUnusableReportsCannotPublish() throws Exception {
        mode = "invalid";
        publish().andExpect(status().isBadGateway());
        mode = "busy";
        publish().andExpect(status().isServiceUnavailable());
        mode = "timeout";
        publish().andExpect(status().isGatewayTimeout());
        resume.countDown();
        var other = id("INSERT INTO languages(code,name,position) VALUES (?,'Other',2) RETURNING id", admin);
        db.update("UPDATE stages SET language_id = ? WHERE id = ?", other, stage);
        int before = CALLS.get();
        publish().andExpect(status().isConflict())
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/unsupported-grader-language"));
        assertThat(CALLS.get()).isEqualTo(before);
        student("/mission").andExpect(status().isNotFound());
    }

    @Test
    void failingReferenceOrInvalidTestDataDoesNotReplaceThePublishedRevision() throws Exception {
        publish().andExpect(status().isOk());
        admin(patch(path), "{\"title\":\"Draft edit\"}").andExpect(status().isOk());
        mode = "wrong";
        publish().andExpect(status().isConflict());
        String unsafeInteger = TESTS.replace("\"args\":[1]", "\"args\":[9007199254740993]");
        admin(patch(path), "{\"testCases\":" + unsafeInteger + "}").andExpect(status().isOk());
        publish().andExpect(status().isBadRequest());
        assertThat(CALLS.get()).isEqualTo(2);
        student("/mission").andExpect(jsonPath("$.title").value("Mission"))
            .andExpect(jsonPath("$.testCases[0].args[0]").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"edit", "archive", "slug", "position"})
    void rejectsChangesWhileTheGraderIsWorking(String race) throws Exception {
        publish().andExpect(status().isOk());
        admin(patch(path), "{\"title\":\"Pending\",\"slug\":\"next\",\"position\":3}").andExpect(status().isOk());
        mode = "wait";
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var pending = executor.submit(this::publish);
            try {
                assertThat(grading.await(5, TimeUnit.SECONDS)).isTrue();
                switch (race) {
                    case "edit" -> admin(patch(path), "{\"title\":\"Changed during grading\"}")
                        .andExpect(status().isOk());
                    case "archive" -> admin(delete(path), "").andExpect(status().isNoContent());
                    case "slug" -> create("next");
                    case "position" -> {
                        String other = create("other");
                        admin(patch(other), "{\"position\":3}").andExpect(status().isOk());
                    }
                    default -> throw new AssertionError(race);
                }
            } finally {
                resume.countDown();
            }
            pending.get(5, TimeUnit.SECONDS).andExpect(status().isConflict());
        }
        if ("archive".equals(race)) {
            student("/mission").andExpect(status().isNotFound());
        } else {
            student("/mission").andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Mission"));
        }
        student("/next").andExpect(status().isNotFound());
    }

    @Test
    void republicationPromotesPlacementAndPreservesTheEvaluatedRevisionAndTestResult() throws Exception {
        String published = publish().andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        UUID revision = UUID.fromString(JsonPath.read(published, "$.problem.revisionId"));
        UUID problem = UUID.fromString(JsonPath.read(published, "$.problem.id"));
        UUID submission = id("""
            INSERT INTO submissions(user_id,problem_id,problem_revision_id,language,code,status,tests_total,
                tests_passed,finished_at) VALUES (?,?,?,'PYTHON','fixture','ACCEPTED',3,3,now()) RETURNING id
            """, user, problem, revision);
        UUID result = id("""
            INSERT INTO test_results(submission_id,problem_revision_id,test_case_id,test_index,status,actual_output)
            SELECT ?,?,id,position,'PASSED','1'::jsonb FROM test_cases WHERE problem_revision_id=? AND position=1
            RETURNING id
            """, submission, revision, revision);
        UUID next = resource(admin(post("/api/v1/admin/stages/" + stage + "/sectors"), "{\"name\":\"Next\"}"), "$.id");
        admin(patch(path), """
            {"slug":"new-mission","sectorId":"%s","position":4,"title":"Updated","referenceSolution":"new reference"}
            """.formatted(next)).andExpect(status().isOk());
        publish().andExpect(status().isOk()).andExpect(jsonPath("$.problem.position").value(4))
            .andExpect(jsonPath("$.problem.sectorId").value(next.toString()));
        assertThat(received.path("code").stringValue()).isEqualTo("new reference");
        student("/mission").andExpect(status().isNotFound());
        student("/new-mission").andExpect(jsonPath("$.solved").value(true))
            .andExpect(jsonPath("$.title").value("Updated"))
            .andExpect(content().string(not(containsString("new reference"))));
        assertThat(id("""
            SELECT s.problem_revision_id FROM submissions s JOIN test_results t ON t.submission_id=s.id
            JOIN test_cases c ON c.id=t.test_case_id JOIN problem_revisions r ON r.id=c.problem_revision_id
            WHERE s.id=? AND t.id=? AND r.id=s.problem_revision_id AND t.problem_revision_id=r.id
                AND r.status='SUPERSEDED' AND r.reference_solution=? AND c.expected=t.actual_output
                AND c.position=t.test_index AND t.status='PASSED'
            """, submission, result, REFERENCE)).isEqualTo(revision);
    }

    private UUID id(String statement, Object... args) {
        return db.queryForObject(statement, UUID.class, args);
    }

    private UUID resource(ResultActions result, String jsonPath) throws Exception {
        return UUID.fromString(JsonPath.read(result.andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString(), jsonPath));
    }

    private ResultActions publish() throws Exception {
        return admin(post(path + "/publish"), "");
    }

    private ResultActions admin(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.with(jwt().jwt(t -> t.subject(admin).claim("email", "a@test")))
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    private ResultActions student(String suffix) throws Exception {
        return mvc.perform(get(PUBLIC + suffix).with(jwt().jwt(t -> t.subject(learner))));
    }
}
