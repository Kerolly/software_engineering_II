package com.ttvz.kodeling.problems.admin;

import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.common.exception.ConflictException;
import com.ttvz.kodeling.common.exception.ResourceNotFoundException;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.AdminProblemEditor;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.AdminProblemPage;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.AdminProblemSummary;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.EditorTestCase;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.ProblemStatus;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

@Repository
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class AdminProblemReader {
    private static final String SUMMARY = """
        SELECT p.id, p.status, coalesce(r.status = 'DRAFT', false) AS has_draft,
               r.id AS revision_id, r.status AS revision_status, r.title, r.difficulty,
               CASE WHEN dp.problem_revision_id IS NULL THEN p.slug ELSE dp.slug END AS slug,
               s.stage_id, s.id AS sector_id, coalesce(dp.position, p.position) AS position
        FROM problems p
        LEFT JOIN LATERAL (
            SELECT id, status, title, difficulty FROM problem_revisions WHERE problem_id = p.id
            ORDER BY CASE status WHEN 'DRAFT' THEN 0 WHEN 'PUBLISHED' THEN 1 ELSE 2 END, revision_number DESC
            LIMIT 1
        ) r ON true
        LEFT JOIN problem_draft_placements dp ON dp.problem_revision_id = r.id AND r.status = 'DRAFT'
        JOIN sectors s ON s.id = coalesce(dp.sector_id, p.sector_id)
        """;
    private static final String FILTER = """
        WHERE (CAST(:status AS text) IS NULL OR status = :status
               OR (:status = 'DRAFT' AND status = 'PUBLISHED' AND has_draft))
        """;

    private final JdbcClient sql;
    private final ObjectReader arguments;

    AdminProblemReader(JdbcClient sql, ObjectMapper mapper) {
        this.sql = sql;
        this.arguments = mapper.readerForListOf(Object.class).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    public AdminProblemPage list(ProblemStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("page must be non-negative and size must be between 1 and 100");
        }
        String filter = status == null ? null : status.name();
        String from = " FROM (" + SUMMARY + ") editor " + FILTER;
        long total = sql.sql("SELECT count(*)" + from).param("status", filter).query(Long.class).single();
        var rows = sql.sql("SELECT *" + from + " ORDER BY id DESC LIMIT :size OFFSET :offset")
            .param("status", filter).param("size", size).param("offset", (long) page * size)
            .query(AdminProblemSummary.class).list();
        return new AdminProblemPage(rows, page, size, total, Math.ceilDiv(total, size));
    }

    public AdminProblemSummary summary(UUID id) {
        return sql.sql(SUMMARY + " WHERE p.id = ?").param(id).query(AdminProblemSummary.class).optional()
            .orElseThrow(() -> new ResourceNotFoundException("Problem not found"));
    }

    private record Content(String statementMarkdown, String parameterSignature, String starterCode,
                           String referenceSolution) {
    }

    public AdminProblemEditor editor(UUID id) {
        AdminProblemSummary summary = summary(id);
        UUID revision = summary.revisionId();
        var content = sql.sql("""
            SELECT statement_markdown, parameter_signature, starter_code, reference_solution
            FROM problem_revisions WHERE id = ?
            """).param(revision).query(Content.class).optional().orElse(new Content(null, null, null, null));
        var tests = sql.sql("""
            SELECT args, expected, description FROM test_cases WHERE problem_revision_id = ? ORDER BY position
            """).param(revision).query((rs, i) -> {
                String args = rs.getString("args");
                return new EditorTestCase(args == null ? null : arguments.readValue(args),
                    json(rs.getString("expected")), rs.getString("description"));
            }).list();
        var hints = sql.sql("SELECT text FROM hints WHERE problem_revision_id = ? ORDER BY position")
            .param(revision).query((rs, i) -> rs.getString(1)).list();
        var tags = sql.sql("""
            SELECT t.name FROM problem_tags pt JOIN tags t ON t.id = pt.tag_id
            WHERE pt.problem_revision_id = ? ORDER BY t.name
            """).param(revision).query(String.class).list();
        return new AdminProblemEditor(summary, content.statementMarkdown(), content.parameterSignature(),
            content.starterCode(), content.referenceSolution(), tests, hints, tags);
    }

    public Grading.Snapshot snapshot(UUID id) {
        var editor = editor(id);
        var problem = editor.problem();
        if (problem.status() == ProblemStatus.ARCHIVED || problem.revisionId() == null) {
            throw new ConflictException("Problem has no editable revision");
        }
        String language = sql.sql("""
            SELECT l.code FROM sectors s JOIN stages st ON st.id = s.stage_id JOIN languages l ON l.id = st.language_id
            WHERE s.id = ? AND s.archived_at IS NULL AND st.status <> 'ARCHIVED' AND l.archived_at IS NULL
            """).param(problem.sectorId()).query(String.class).optional()
            .orElseThrow(() -> new ConflictException("Curriculum branch is archived"));
        // Every editor save updates this row, even when it only edits tests or placement.
        String version = sql.sql("SELECT xmin::text FROM problem_revisions WHERE id = ?")
            .param(problem.revisionId()).query(String.class).single();
        var positions = sql.sql("SELECT position FROM test_cases WHERE problem_revision_id = ? ORDER BY position")
            .param(problem.revisionId()).query(Integer.class).list();
        return new Grading.Snapshot(editor, language, version, positions);
    }

    private JsonNode json(String text) {
        return text == null ? null : DraftChanges.JSON.readTree(text);
    }
}
