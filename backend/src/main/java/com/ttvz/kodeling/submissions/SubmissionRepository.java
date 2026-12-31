package com.ttvz.kodeling.submissions;

import com.ttvz.kodeling.submissions.dto.SubmissionPage;
import com.ttvz.kodeling.submissions.dto.SubmissionResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

@Repository
class SubmissionRepository {
    private static final String IN_FLIGHT = "status IN ('PENDING', 'RUNNING')";

    private final JdbcClient jdbc;
    private final ObjectReader reader;

    SubmissionRepository(JdbcClient jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.reader = mapper.readerFor(Object.class).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    /** Serializes admissions until the transaction ends, so two requests cannot both pass a limit. */
    void lockAdmission(UUID userId) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('kodeling.submissions'))").query((rs, row) -> 0).single();
        // The account could have been blocked after the request passed the authorization filter.
        if (!jdbc.sql("SELECT status = 'ACTIVE' FROM users WHERE id = :id FOR SHARE")
            .param("id", userId).query(Boolean.class).single()) {
            throw new AccessDeniedException("Access denied");
        }
    }

    /** Gives up on submissions lost with a restart, which would otherwise stay in flight forever. */
    int expireStale() {
        return jdbc.sql("UPDATE submissions SET status = 'INTERNAL_ERROR', finished_at = CURRENT_TIMESTAMP "
            + "WHERE " + IN_FLIGHT + " AND submitted_at < CURRENT_TIMESTAMP - INTERVAL '5 minutes'").update();
    }

    long inFlight(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM submissions WHERE user_id = :userId AND " + IN_FLIGHT)
            .param("userId", userId).query(Long.class).single();
    }

    long inFlight() {
        return jdbc.sql("SELECT count(*) FROM submissions WHERE " + IN_FLIGHT).query(Long.class).single();
    }

    /** Seconds until the user may submit again, or empty while under the per-minute limit. */
    Optional<Long> secondsUntilAllowed(UUID userId, int perMinute) {
        return jdbc.sql("""
            SELECT greatest(1, ceil(extract(epoch FROM submitted_at + INTERVAL '1 minute' - CURRENT_TIMESTAMP)))
            FROM submissions
            WHERE user_id = :userId AND submitted_at > CURRENT_TIMESTAMP - INTERVAL '1 minute'
            ORDER BY submitted_at DESC OFFSET :offset LIMIT 1
            """).param("userId", userId).param("offset", perMinute - 1).query(Long.class).optional();
    }

    UUID insert(UUID userId, UUID revisionId, String code, int testsTotal) {
        return jdbc.sql("""
            INSERT INTO submissions (user_id, problem_id, problem_revision_id, language, code, tests_total)
            SELECT :userId, problem_id, id, 'PYTHON', :code, :total FROM problem_revisions WHERE id = :revisionId
            RETURNING id
            """).param("userId", userId).param("revisionId", revisionId).param("code", code)
            .param("total", testsTotal).query(UUID.class).single();
    }

    boolean markRunning(UUID id) {
        return jdbc.sql("UPDATE submissions SET status = 'RUNNING' WHERE id = :id AND status = 'PENDING'")
            .param("id", id).update() == 1;
    }

    /** False when the submission already has a final status, which never changes. */
    boolean finish(UUID id, SubmissionStatus status, int testsPassed) {
        return jdbc.sql("UPDATE submissions SET status = :status, tests_passed = :passed, "
                + "finished_at = CURRENT_TIMESTAMP WHERE id = :id AND " + IN_FLIGHT)
            .param("status", status.name()).param("passed", testsPassed).param("id", id).update() == 1;
    }

    void saveReward(UUID id, String reward) {
        jdbc.sql("UPDATE submissions SET reward = CAST(:reward AS jsonb) WHERE id = :id")
            .param("reward", reward).param("id", id).update();
    }

    void insertResult(UUID submissionId, Grader.Result result, String actualOutput, Grader.Error error) {
        int rows = jdbc.sql("""
            INSERT INTO test_results (submission_id, problem_revision_id, test_case_id, test_index, status,
                actual_output, stdout, error_type, error_message, error_line, runtime_ms)
            SELECT s.id, s.problem_revision_id, t.id, t.position, :status,
                CAST(:actual AS jsonb), :stdout, :type, :message, :line, :runtime
            FROM submissions s JOIN test_cases t ON t.problem_revision_id = s.problem_revision_id
            WHERE s.id = :submissionId AND t.position = :index
            """)
            .param("status", result.status().name()).param("actual", actualOutput).param("stdout", result.stdout())
            .param("type", error == null ? null : error.type())
            .param("message", error == null ? null : error.message())
            .param("line", error == null || error.line() == null || error.line() < 1 ? null : error.line())
            .param("runtime", Math.max(0, result.runtimeMs()))
            .param("submissionId", submissionId).param("index", result.index())
            .update();
        if (rows != 1) {
            throw new IllegalStateException("No test " + result.index() + " for submission " + submissionId);
        }
    }

    Optional<Header> find(UUID userId, UUID id) {
        return jdbc.sql("""
            SELECT s.id, p.slug, s.language, s.status, s.code, s.tests_total, s.tests_passed,
                   s.submitted_at, s.finished_at, s.reward
            FROM submissions s JOIN problems p ON p.id = s.problem_id
            WHERE s.id = :id AND s.user_id = :userId
            """).param("id", id).param("userId", userId).query((rs, row) -> new Header(
                rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("language"),
                SubmissionStatus.valueOf(rs.getString("status")), rs.getString("code"),
                rs.getInt("tests_total"), rs.getInt("tests_passed"),
                instant(rs, "submitted_at"), instant(rs, "finished_at"), rs.getString("reward"))).optional();
    }

    List<SubmissionResponse.SubmissionTestResult> results(UUID submissionId) {
        return jdbc.sql("""
            SELECT r.test_index, r.status, t.description, t.args, t.expected, r.actual_output, r.stdout,
                   r.error_type, r.error_message, r.error_line, r.runtime_ms
            FROM test_results r JOIN test_cases t ON t.id = r.test_case_id
            WHERE r.submission_id = :id ORDER BY r.test_index
            """).param("id", submissionId).query((rs, row) -> {
                String type = rs.getString("error_type");
                return new SubmissionResponse.SubmissionTestResult(rs.getInt("test_index"),
                    TestStatus.valueOf(rs.getString("status")), rs.getString("description"),
                    list(rs.getString("args")), json(rs.getString("expected")), json(rs.getString("actual_output")),
                    rs.getString("stdout"),
                    type == null ? null : new SubmissionResponse.SubmissionError(type, rs.getString("error_message"),
                        rs.getObject("error_line", Integer.class)),
                    rs.getObject("runtime_ms", Integer.class));
            }).list();
    }

    long count(UUID userId, String slug) {
        return jdbc.sql("SELECT count(*) FROM submissions s JOIN problems p ON p.id = s.problem_id "
                + "WHERE s.user_id = :userId AND p.slug = :slug")
            .param("userId", userId).param("slug", slug).query(Long.class).single();
    }

    List<SubmissionPage.SubmissionSummary> list(UUID userId, String slug, int size, long offset) {
        return jdbc.sql("""
            SELECT s.id, s.language, s.status, s.tests_total, s.tests_passed, s.submitted_at
            FROM submissions s JOIN problems p ON p.id = s.problem_id
            WHERE s.user_id = :userId AND p.slug = :slug
            ORDER BY s.submitted_at DESC, s.id DESC LIMIT :size OFFSET :offset
            """).param("userId", userId).param("slug", slug).param("size", size).param("offset", offset)
            .query((rs, row) -> new SubmissionPage.SubmissionSummary(rs.getObject("id", UUID.class),
                rs.getString("language"),
                SubmissionStatus.valueOf(rs.getString("status")), rs.getInt("tests_total"),
                rs.getInt("tests_passed"), instant(rs, "submitted_at"))).list();
    }

    private Object json(String value) {
        return value == null ? null : reader.readValue(value);
    }

    @SuppressWarnings("unchecked")
    private List<Object> list(String value) {
        return (List<Object>) json(value);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        var value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    record Header(UUID id, String problemSlug, String language, SubmissionStatus status, String code,
                  int testsTotal, int testsPassed, Instant submittedAt, Instant finishedAt, String reward) {
    }
}
