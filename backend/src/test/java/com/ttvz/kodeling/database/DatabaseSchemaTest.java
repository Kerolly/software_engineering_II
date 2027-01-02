package com.ttvz.kodeling.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class DatabaseSchemaTest {

    private final DataSource dataSource;
    private Connection connection;

    @Autowired
    DatabaseSchemaTest(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @BeforeEach
    void beginTransaction() throws SQLException {
        connection = dataSource.getConnection();
        connection.setAutoCommit(false);
    }

    @AfterEach
    void rollBackFixtures() throws SQLException {
        if (connection != null) {
            try (Connection testConnection = connection) {
                testConnection.rollback();
            }
        }
    }

    @Test
    void seedsPythonAsTheEnabledFirstLanguageWithAUuidV7() throws SQLException {
        assertThat(pythonId().version()).isEqualTo(7);
        assertThat(scalar("SELECT name FROM languages WHERE code = 'PYTHON'", String.class)).isEqualTo("Python");
        assertThat(scalar("SELECT position FROM languages WHERE code = 'PYTHON'", Integer.class)).isEqualTo(1);
        assertThat(scalar("SELECT enabled FROM languages WHERE code = 'PYTHON'", Boolean.class)).isTrue();
    }

    @Test
    void storesValidCurriculumAndAllowsTheSamePositionUnderDifferentParents() throws SQLException {
        UUID languageId = newLanguage();
        UUID stageId = stage(languageId, 1);
        UUID sectorId = sector(stageId, 1);
        UUID problemId = problem(sectorId, 1);
        problem(sector(stageId, 2), 1);
        sector(stage(languageId, 2), 1);
        stage(newLanguage(), 1);

        assertThat(scalar("""
            SELECT l.id FROM problems p
            JOIN sectors s ON s.id = p.sector_id
            JOIN stages st ON st.id = s.stage_id
            JOIN languages l ON l.id = st.language_id
            WHERE p.id = ?
            """, UUID.class, problemId)).isEqualTo(languageId);
        assertThat(scalar("SELECT status FROM stages WHERE id = ?", String.class, stageId)).isEqualTo("DRAFT");
        assertThat(scalar("SELECT status FROM problems WHERE id = ?", String.class, problemId)).isEqualTo("DRAFT");
    }

    @Test
    void rejectsCurriculumRowsWithoutTheirParents() throws SQLException {
        UUID missingId = UUID.randomUUID();
        assertViolation("23503", "stages_language_id_fkey",
            "INSERT INTO stages (language_id, name, position) VALUES (?, 'Stage', 1)", missingId);
        assertViolation("23503", "sectors_stage_id_fkey",
            "INSERT INTO sectors (stage_id, name, position) VALUES (?, 'Sector', 1)", missingId);
        assertViolation("23503", "problems_sector_id_fkey",
            "INSERT INTO problems (sector_id, position) VALUES (?, 1)", missingId);
    }

    @Test
    void rejectsDuplicateCurriculumPositions() throws SQLException {
        UUID languageId = newLanguage();
        UUID stageId = stage(languageId, 1);
        UUID sectorId = sector(stageId, 1);
        problem(sectorId, 1);

        assertViolation("23505", "uq_languages_position",
            "INSERT INTO languages (code, name, position) VALUES (?, 'Other', 1)", UUID.randomUUID().toString());
        assertViolation("23505", "uq_stages_position",
            "INSERT INTO stages (language_id, name, position) VALUES (?, 'Other', 1)", languageId);
        assertViolation("23505", "uq_sectors_position",
            "INSERT INTO sectors (stage_id, name, position) VALUES (?, 'Other', 1)", stageId);
        assertViolation("23505", "uq_problems_position",
            "INSERT INTO problems (sector_id, position) VALUES (?, 1)", sectorId);
    }

    @Test
    void reordersCurriculumAtomicallyWithDeferredUniqueness() throws SQLException {
        UUID firstLanguage = newLanguage();
        UUID secondLanguage = newLanguage();
        int firstLanguagePosition = position("languages", firstLanguage);
        int secondLanguagePosition = position("languages", secondLanguage);
        UUID firstStage = stage(firstLanguage, 1);
        UUID secondStage = stage(firstLanguage, 2);
        UUID firstSector = sector(firstStage, 1);
        UUID secondSector = sector(firstStage, 2);
        UUID firstProblem = problem(firstSector, 1);
        UUID secondProblem = problem(firstSector, 2);

        String constraints = "uq_languages_position, uq_stages_position, uq_sectors_position, uq_problems_position";
        execute("SET CONSTRAINTS " + constraints + " DEFERRED");
        swapPositions("languages", firstLanguage, secondLanguage, firstLanguagePosition, secondLanguagePosition);
        swapPositions("stages", firstStage, secondStage, 1, 2);
        swapPositions("sectors", firstSector, secondSector, 1, 2);
        swapPositions("problems", firstProblem, secondProblem, 1, 2);
        execute("SET CONSTRAINTS " + constraints + " IMMEDIATE");

        assertThat(position("languages", firstLanguage)).isEqualTo(secondLanguagePosition);
        assertThat(position("stages", firstStage)).isEqualTo(2);
        assertThat(position("sectors", firstSector)).isEqualTo(2);
        assertThat(position("problems", firstProblem)).isEqualTo(2);
        assertThat(position("problems", secondProblem)).isEqualTo(1);
    }

    @Test
    void rejectsInvalidDuplicateAndMissingPublishedSlugs() throws SQLException {
        UUID sectorId = newSector();
        UUID first = problem(sectorId, 1);
        UUID second = problem(sectorId, 2);
        String slug = "test-" + first;
        execute("UPDATE problems SET slug = ? WHERE id = ?", slug, first);

        assertViolation("23514", "chk_problems_slug", "UPDATE problems SET slug = 'Bad--Slug' WHERE id = ?", second);
        assertViolation("23505", "problems_slug_key", "UPDATE problems SET slug = ? WHERE id = ?", slug, second);
        assertViolation("23514", "chk_problems_published_slug",
            "UPDATE problems SET status = 'PUBLISHED' WHERE id = ?", second);
    }

    @Test
    void limitsEachRevisionToThreeHints() throws SQLException {
        UUID revisionId = revision(problem(newSector(), 1), 1, "DRAFT");
        hint(revisionId, 1);
        hint(revisionId, 2);
        hint(revisionId, 3);

        assertViolation("23514", "hints_position_check",
            "INSERT INTO hints (problem_revision_id, position) VALUES (?, 4)", revisionId);
        assertViolation("23505", "uq_hints_position",
            "INSERT INTO hints (problem_revision_id, position) VALUES (?, 3)", revisionId);
    }

    @Test
    void allowsOneDraftAndOneCurrentPublishedRevisionBesideHistory() throws SQLException {
        UUID problemId = problem(newSector(), 1);
        revision(problemId, 1, "SUPERSEDED");
        revision(problemId, 2, "PUBLISHED");
        revision(problemId, 3, "DRAFT");

        assertViolation("23505", "uq_problem_revisions_draft", """
            INSERT INTO problem_revisions (problem_id, revision_number) VALUES (?, 4)
            """, problemId);
        assertViolation("23505", "uq_problem_revisions_published", """
            INSERT INTO problem_revisions (problem_id, revision_number, status, published_at)
            VALUES (?, 4, 'PUBLISHED', CURRENT_TIMESTAMP)
            """, problemId);
    }

    @Test
    void rejectsSubmissionsForARevisionOfAnotherProblem() throws SQLException {
        UUID sectorId = newSector();
        UUID firstProblem = problem(sectorId, 1);
        UUID secondProblem = problem(sectorId, 2);
        UUID revisionId = revision(firstProblem, 1, "PUBLISHED");

        assertViolation("23503", "fk_submissions_revision", """
            INSERT INTO submissions (user_id, problem_id, problem_revision_id, language, code, tests_total)
            VALUES (?, ?, ?, 'PYTHON', 'pass', 1)
            """, user("USER"), secondProblem, revisionId);
    }

    @Test
    void rejectsTestResultsFromAnotherRevisionOrAtTheWrongIndex() throws SQLException {
        UUID problemId = problem(newSector(), 1);
        UUID oldRevision = revision(problemId, 1, "SUPERSEDED");
        UUID newRevision = revision(problemId, 2, "PUBLISHED");
        UUID oldTest = testCase(oldRevision, 1);
        UUID newTest = testCase(newRevision, 1);
        UUID submissionId = submission(user("USER"), problemId, oldRevision);
        String resultSql = """
            INSERT INTO test_results (submission_id, problem_revision_id, test_case_id, test_index, status)
            VALUES (?, ?, ?, ?, 'PASSED')
            """;

        assertViolation("23503", "fk_test_results_submission", resultSql, submissionId, newRevision, newTest, 1);
        assertViolation("23503", "fk_test_results_test_case", resultSql, submissionId, oldRevision, newTest, 1);
        assertViolation("23503", "fk_test_results_test_case", resultSql, submissionId, oldRevision, oldTest, 2);
        execute(resultSql, submissionId, oldRevision, oldTest, 1);
    }

    @Test
    void rejectsInvalidSubmissionStatusesCountersAndFinishTimestamps() throws SQLException {
        UUID problemId = problem(newSector(), 1);
        UUID revisionId = revision(problemId, 1, "PUBLISHED");
        UUID submissionId = submission(user("USER"), problemId, revisionId);

        assertViolation("23514", "chk_submissions_status",
            "UPDATE submissions SET status = 'UNKNOWN' WHERE id = ?", submissionId);
        assertViolation("23514", "submissions_tests_total_check",
            """
            UPDATE submissions SET tests_total = 0, tests_passed = 0, status = 'PENDING', finished_at = NULL
            WHERE id = ?
            """, submissionId);
        assertViolation("23514", "chk_submissions_tests_passed",
            "UPDATE submissions SET status = 'WRONG_ANSWER', tests_passed = 2 WHERE id = ?", submissionId);
        assertViolation("23514", "chk_submissions_accepted",
            "UPDATE submissions SET tests_passed = 0 WHERE id = ?", submissionId);
        assertViolation("23514", "chk_submissions_finished_at",
            "UPDATE submissions SET finished_at = NULL WHERE id = ?", submissionId);
    }

    @Test
    void preventsRepeatXpAwardsInTheSameOrAnotherRevision() throws SQLException {
        UUID userId = user("USER");
        UUID problemId = problem(newSector(), 1);
        UUID firstRevision = revision(problemId, 1, "SUPERSEDED");
        UUID secondRevision = revision(problemId, 2, "PUBLISHED");
        UUID firstSubmission = submission(userId, problemId, firstRevision);
        UUID sameRevisionRetry = submission(userId, problemId, firstRevision);
        UUID nextRevisionRetry = submission(userId, problemId, secondRevision);
        String awardSql = """
            INSERT INTO xp_events (user_id, problem_id, submission_id, base_xp, hints_used, xp_awarded)
            VALUES (?, ?, ?, 10, 0, 10)
            """;
        execute(awardSql, userId, problemId, firstSubmission);

        assertViolation("23505", "uq_xp_events_user_problem", awardSql, userId, problemId, sameRevisionRetry);
        assertViolation("23505", "uq_xp_events_user_problem", awardSql, userId, problemId, nextRevisionRetry);
    }

    @Test
    void rejectsXpAwardsForAnotherUsersOrProblemsSubmission() throws SQLException {
        UUID userId = user("USER");
        UUID otherUser = user("USER");
        UUID sectorId = newSector();
        UUID problemId = problem(sectorId, 1);
        UUID otherProblem = problem(sectorId, 2);
        UUID submissionId = submission(userId, problemId, revision(problemId, 1, "PUBLISHED"));
        String awardSql = """
            INSERT INTO xp_events (user_id, problem_id, submission_id, base_xp, hints_used, xp_awarded)
            VALUES (?, ?, ?, 10, 0, 10)
            """;

        assertViolation("23503", "fk_xp_events_submission", awardSql, otherUser, problemId, submissionId);
        assertViolation("23503", "fk_xp_events_submission", awardSql, userId, otherProblem, submissionId);
    }

    @Test
    void rejectsDuplicateHintRevealsBadgesAndStageUnlocks() throws SQLException {
        UUID userId = user("USER");
        UUID stageId = stage(newLanguage(), 1);
        UUID problemId = problem(sector(stageId, 1), 1);
        UUID hintId = hint(revision(problemId, 1, "PUBLISHED"), 1);
        UUID badgeId = insert("""
            INSERT INTO badges (code, name, description, rule_type, threshold)
            VALUES (?, 'First Launch', 'First solve', 'SOLVED_COUNT', 1) RETURNING id
            """, UUID.randomUUID().toString());
        String revealSql = "INSERT INTO hint_reveals (user_id, hint_id) VALUES (?, ?)";
        String badgeSql = "INSERT INTO user_badges (user_id, badge_id) VALUES (?, ?)";
        String unlockSql = "INSERT INTO user_stage_unlocks (user_id, stage_id) VALUES (?, ?)";
        execute(revealSql, userId, hintId);
        execute(badgeSql, userId, badgeId);
        execute(unlockSql, userId, stageId);

        assertViolation("23505", "uq_hint_reveals_user_hint", revealSql, userId, hintId);
        assertViolation("23505", "user_badges_pkey", badgeSql, userId, badgeId);
        assertViolation("23505", "user_stage_unlocks_pkey", unlockSql, userId, stageId);
    }

    @Test
    void acceptsAnOptionalReasonAndRequiresConsistentBlockingDetails() throws SQLException {
        UUID userId = user("USER");
        UUID adminId = user("ADMIN");
        String blockSql = """
            UPDATE users
            SET status = 'BLOCKED', blocked_reason = ?, blocked_note = 'Optional note',
                blocked_by = ?, blocked_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """;

        execute(blockSql, null, adminId, userId);
        assertThat(scalar("SELECT blocked_reason FROM users WHERE id = ?", String.class, userId)).isNull();
        assertViolation("23514", "chk_users_blocking", blockSql, "", adminId, userId);
        assertViolation("23514", "chk_users_blocking", blockSql, "   ", adminId, userId);
        assertViolation("23514", "chk_users_blocking", blockSql, "\t\n", adminId, userId);
        assertViolation("23514", "chk_users_blocking", blockSql, "a".repeat(501), adminId, userId);
        assertViolation("23514", "chk_users_blocking", blockSql, null, null, userId);
        assertViolation("23514", "chk_users_blocking", "UPDATE users SET blocked_at = NULL WHERE id = ?", userId);
        assertViolation("23514", "chk_users_blocking", "UPDATE users SET status = 'ACTIVE' WHERE id = ?", userId);
        execute(blockSql, "Reason", adminId, userId);

        assertThat(scalar("SELECT blocked_by FROM users WHERE id = ?", UUID.class, userId)).isEqualTo(adminId);
        assertThat(scalar("SELECT blocked_note FROM users WHERE id = ?", String.class, userId))
            .isEqualTo("Optional note");
    }

    private UUID pythonId() throws SQLException {
        return scalar("SELECT id FROM languages WHERE code = 'PYTHON'", UUID.class);
    }

    private UUID newLanguage() throws SQLException {
        return insert("""
            INSERT INTO languages (code, name, position)
            SELECT ?, 'Test language', MAX(position) + 1 FROM languages RETURNING id
            """, UUID.randomUUID().toString());
    }

    private UUID stage(UUID languageId, int position) throws SQLException {
        return insert("INSERT INTO stages (language_id, name, position) VALUES (?, 'Stage', ?) RETURNING id",
            languageId, position);
    }

    private UUID sector(UUID stageId, int position) throws SQLException {
        return insert("INSERT INTO sectors (stage_id, name, position) VALUES (?, 'Sector', ?) RETURNING id",
            stageId, position);
    }

    private UUID newSector() throws SQLException {
        int position = scalar("""
            SELECT COALESCE(MAX(position), 0) + 1 FROM stages WHERE language_id = ?
            """, Integer.class, pythonId());
        return sector(stage(pythonId(), position), 1);
    }

    private UUID problem(UUID sectorId, int position) throws SQLException {
        return insert("INSERT INTO problems (sector_id, position) VALUES (?, ?) RETURNING id", sectorId, position);
    }

    private UUID revision(UUID problemId, int number, String status) throws SQLException {
        return insert("""
            INSERT INTO problem_revisions (problem_id, revision_number, status, published_at)
            VALUES (?, ?, ?, CASE WHEN ? = 'DRAFT' THEN NULL ELSE CURRENT_TIMESTAMP END) RETURNING id
            """, problemId, number, status, status);
    }

    private UUID testCase(UUID revisionId, int position) throws SQLException {
        return insert("""
            INSERT INTO test_cases (problem_revision_id, position, args, expected, description)
            VALUES (?, ?, '[]', '1', 'Example') RETURNING id
            """, revisionId, position);
    }

    private UUID hint(UUID revisionId, int position) throws SQLException {
        return insert("""
            INSERT INTO hints (problem_revision_id, position, text) VALUES (?, ?, 'Hint') RETURNING id
            """, revisionId, position);
    }

    private UUID user(String role) throws SQLException {
        String subject = UUID.randomUUID().toString();
        return insert("""
            INSERT INTO users (auth_subject, email, display_name, role)
            VALUES (?, ?, 'Test user', ?) RETURNING id
            """, subject, subject + "@example.test", role);
    }

    private UUID submission(UUID userId, UUID problemId, UUID revisionId) throws SQLException {
        return insert("""
            INSERT INTO submissions (user_id, problem_id, problem_revision_id, language, code, status,
                                     tests_total, tests_passed, finished_at)
            VALUES (?, ?, ?, 'PYTHON', 'pass', 'ACCEPTED', 1, 1, CURRENT_TIMESTAMP) RETURNING id
            """, userId, problemId, revisionId);
    }

    private int position(String table, UUID id) throws SQLException {
        return scalar("SELECT position FROM " + table + " WHERE id = ?", Integer.class, id);
    }

    private void swapPositions(String table, UUID first, UUID second, int firstPosition, int secondPosition)
        throws SQLException {
        String update = "UPDATE " + table + " SET position = ? WHERE id = ?";
        execute(update, secondPosition, first);
        execute(update, firstPosition, second);
    }

    private void assertViolation(String state, String constraint, String sql, Object... parameters)
        throws SQLException {
        var savepoint = connection.setSavepoint();
        try {
            var failure = assertThrows(PSQLException.class, () -> execute(sql, parameters));
            assertThat(failure.getSQLState()).isEqualTo(state);
            assertThat(failure.getServerErrorMessage().getConstraint()).isEqualTo(constraint);
        } finally {
            connection.rollback(savepoint);
            connection.releaseSavepoint(savepoint);
        }
    }

    private UUID insert(String sql, Object... parameters) throws SQLException {
        return scalar(sql, UUID.class, parameters);
    }

    private void execute(String sql, Object... parameters) throws SQLException {
        try (var statement = prepare(sql, parameters)) {
            statement.executeUpdate();
        }
    }

    private <T> T scalar(String sql, Class<T> type, Object... parameters) throws SQLException {
        try (var statement = prepare(sql, parameters); var result = statement.executeQuery()) {
            assertThat(result.next()).as("SQL returns one row: %s", sql).isTrue();
            T value = result.getObject(1, type);
            assertThat(result.next()).as("SQL returns only one row: %s", sql).isFalse();
            return value;
        }
    }

    private PreparedStatement prepare(String sql, Object... parameters) throws SQLException {
        var statement = connection.prepareStatement(sql);
        try {
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            return statement;
        } catch (SQLException failure) {
            statement.close();
            throw failure;
        }
    }
}
