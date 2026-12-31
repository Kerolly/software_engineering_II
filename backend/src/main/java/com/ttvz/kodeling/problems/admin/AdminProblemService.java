package com.ttvz.kodeling.problems.admin;

import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.common.exception.ConflictException;
import com.ttvz.kodeling.common.exception.ResourceNotFoundException;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.AdminProblemEditor;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.AdminProblemSummary;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.ProblemStatus;
import com.ttvz.kodeling.problems.admin.AdminProblemDtos.RevisionStatus;
import java.sql.SQLException;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@Transactional
class AdminProblemService {
    private final JdbcClient sql;
    private final AdminProblemReader reader;

    AdminProblemService(JdbcClient sql, AdminProblemReader reader) {
        this.sql = sql;
        this.reader = reader;
    }

    private record Placement(UUID sector, int position, String slug) {
    }

    // Same lock as the curriculum editor: parent archival and slot allocation must see each other's commits.
    private void lockCurriculum() {
        sql.sql("LOCK TABLE languages IN SHARE ROW EXCLUSIVE MODE").update();
    }

    public AdminProblemEditor create(DraftChanges changes) {
        lockCurriculum();
        Placement placement = placement(null, changes);
        UUID id = sql.sql("INSERT INTO problems (sector_id, position, slug) VALUES (?, ?, ?) RETURNING id")
            .param(1, placement.sector()).param(2, placement.position()).param(3, placement.slug())
            .query(UUID.class).single();
        UUID draft = sql.sql("INSERT INTO problem_revisions (problem_id, revision_number) VALUES (?, 1) RETURNING id")
            .param(id).query(UUID.class).single();
        return save(id, draft, changes);
    }

    public AdminProblemEditor edit(UUID id, DraftChanges changes) {
        lockCurriculum();
        lockProblem(id);
        AdminProblemSummary current = reader.summary(id);
        if (current.status() == ProblemStatus.ARCHIVED) {
            throw new ConflictException("Problem is archived");
        }
        checkSector(current.sectorId(), null);
        Placement placement = placement(current, changes);
        UUID draft = writableRevision(current);
        if (current.status() == ProblemStatus.PUBLISHED) {
            sql.sql("""
                INSERT INTO problem_draft_placements (problem_revision_id, sector_id, position, slug)
                VALUES (:draft, :sector, :position, :slug)
                ON CONFLICT (problem_revision_id) DO UPDATE SET sector_id = excluded.sector_id,
                    position = excluded.position, slug = excluded.slug
                """).param("draft", draft).param("sector", placement.sector()).param("position", placement.position())
                .param("slug", placement.slug()).update();
        } else {
            sql.sql("UPDATE problems SET sector_id = ?, position = ?, slug = ?, updated_at = now() WHERE id = ?")
                .param(1, placement.sector()).param(2, placement.position()).param(3, placement.slug())
                .param(4, id).update();
        }
        return save(id, draft, changes);
    }

    public void admitEvaluation(UUID admin) {
        sql.sql("SELECT id FROM users WHERE id = ? FOR UPDATE").param(admin).query(UUID.class).single();
        int limit = sql.sql("""
            SELECT coalesce((SELECT value::int FROM app_settings
                WHERE key = 'submissionsPerUserPerMinute'), 5)
            """).query(Integer.class).single();
        int attempts = sql.sql("""
            SELECT count(*) FROM admin_dry_runs WHERE admin_id = ? AND executed_at > now() - interval '1 minute'
            """).param(admin).query(Integer.class).single();
        if (attempts >= limit) {
            throw new GradeFailure(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "grading-rate-limit",
                "Too many grading attempts in the last minute", 60);
        }
        sql.sql("INSERT INTO admin_dry_runs (admin_id) VALUES (?)").param(admin).update();
    }

    public AdminProblemEditor promote(Grading.Snapshot evaluated) {
        var proposed = evaluated.editor().problem();
        lockCurriculum();
        lockProblem(proposed.id());
        var current = reader.snapshot(proposed.id());
        if (!current.equals(evaluated) || !current.editor().problem().hasDraft()) {
            throw new ConflictException("The evaluated draft has changed. Check and publish the current draft.");
        }
        requireAvailable(proposed.id(), proposed.slug(), proposed.sectorId(), proposed.position());
        sql.sql("""
            UPDATE problem_revisions SET status = 'SUPERSEDED', updated_at = now()
            WHERE problem_id = ? AND status = 'PUBLISHED'
            """).param(proposed.id()).update();
        int promoted = sql.sql("""
            UPDATE problem_revisions SET status = 'PUBLISHED', published_at = now(), updated_at = now()
            WHERE id = ? AND problem_id = ? AND status = 'DRAFT'
            """).params(proposed.revisionId(), proposed.id()).update();
        if (promoted != 1) {
            throw new ConflictException("The draft is no longer available");
        }
        sql.sql("UPDATE problems SET status = 'PUBLISHED', slug = ?, sector_id = ?, position = ?, updated_at = now() "
            + "WHERE id = ?").params(proposed.slug(), proposed.sectorId(), proposed.position(), proposed.id()).update();
        sql.sql("DELETE FROM problem_draft_placements WHERE problem_revision_id = ?").param(proposed.revisionId())
            .update();
        return reader.editor(proposed.id());
    }

    public void archive(UUID id) {
        lockCurriculum();
        lockProblem(id);
        sql.sql("UPDATE problems SET status = 'ARCHIVED', updated_at = now() WHERE id = ? AND status <> 'ARCHIVED'")
            .param(id).update();
    }

    private void lockProblem(UUID id) {
        sql.sql("SELECT id FROM problems WHERE id = ? FOR UPDATE").param(id).query(UUID.class).optional()
            .orElseThrow(() -> new ResourceNotFoundException("Problem not found"));
    }

    private record SectorState(UUID stageId, boolean archived) {
    }

    private void checkSector(UUID sector, UUID requestedStage) {
        SectorState parent = sql.sql("""
            SELECT s.stage_id, (s.archived_at IS NOT NULL OR st.status = 'ARCHIVED' OR l.archived_at IS NOT NULL)
                AS archived
            FROM sectors s JOIN stages st ON st.id = s.stage_id JOIN languages l ON l.id = st.language_id
            WHERE s.id = ?
            """).param(sector).query(SectorState.class).optional()
            .orElseThrow(() -> new ResourceNotFoundException("Sector not found"));
        if (requestedStage != null && !requestedStage.equals(parent.stageId())) {
            throw new BadRequestException("stageId must match the sector's stage");
        }
        if (parent.archived()) {
            throw new ConflictException("The selected curriculum branch is archived");
        }
    }

    private Placement placement(AdminProblemSummary current, DraftChanges changes) {
        JsonNode fields = changes.fields();
        if (current == null && !fields.has("sectorId")) {
            throw new BadRequestException("sectorId is required to create a problem");
        }
        UUID sector = fields.has("sectorId") ? changes.uuid("sectorId") : current.sectorId();
        checkSector(sector, fields.has("stageId") ? changes.uuid("stageId") : null);
        int position;
        if (fields.has("position")) {
            position = fields.get("position").intValue();
        } else if (current != null && sector.equals(current.sectorId())) {
            position = current.position();
        } else {
            long next = sql.sql("SELECT coalesce(max(position)::bigint, 0) + 1 FROM problems WHERE sector_id = ?")
                .param(sector).query(Long.class).single();
            if (next > Integer.MAX_VALUE) {
                throw new ConflictException("No free position at the end of the sector");
            }
            position = (int) next;
        }
        String slug = current == null ? null : current.slug();
        if (fields.has("slug")) {
            slug = fields.get("slug").stringValue();
        }
        requireAvailable(current == null ? null : current.id(), slug, sector, position);
        return new Placement(sector, position, slug);
    }

    private void requireAvailable(UUID id, String slug, UUID sector, int position) {
        boolean occupied = sql.sql("""
            SELECT EXISTS (SELECT 1 FROM problems WHERE id IS DISTINCT FROM CAST(:id AS uuid)
                AND (slug = :slug OR (sector_id = :sector AND position = :position)))
            """).param("id", id).param("slug", slug)
            .param("sector", sector).param("position", position).query(Boolean.class).single();
        if (occupied) {
            throw new ConflictException("The slug or sector position is already in use");
        }
    }

    private UUID writableRevision(AdminProblemSummary current) {
        UUID source = current.revisionId();
        if (current.hasDraft()) {
            if (sql.sql("SELECT EXISTS (SELECT 1 FROM submissions WHERE problem_revision_id = ?)")
                .param(source).query(Boolean.class).single()) {
                throw new ConflictException("The draft has already been used for grading");
            }
            return source;
        }
        if (current.status() == ProblemStatus.PUBLISHED && current.revisionStatus() != RevisionStatus.PUBLISHED) {
            throw new ConflictException("Published problem has no current published revision");
        }
        UUID draft = sql.sql("""
            INSERT INTO problem_revisions (problem_id, revision_number)
            SELECT :id, coalesce(max(revision_number), 0) + 1 FROM problem_revisions WHERE problem_id = :id
            RETURNING id
            """).param("id", current.id()).query(UUID.class).single();
        if (source != null) {
            sql.sql("""
                UPDATE problem_revisions d SET (title, difficulty, statement_markdown, parameter_signature,
                    starter_code, reference_solution) = (r.title, r.difficulty, r.statement_markdown,
                    r.parameter_signature, r.starter_code, r.reference_solution)
                FROM problem_revisions r WHERE d.id = ? AND r.id = ?
                """).params(draft, source).update();
            sql.sql("""
                INSERT INTO test_cases (problem_revision_id, position, args, expected, description)
                SELECT ?, position, args, expected, description FROM test_cases WHERE problem_revision_id = ?
                """).params(draft, source).update();
            sql.sql("INSERT INTO hints (problem_revision_id, position, text) "
                + "SELECT ?, position, text FROM hints WHERE problem_revision_id = ?").params(draft, source).update();
            sql.sql("INSERT INTO problem_tags (problem_revision_id, tag_id) "
                + "SELECT ?, tag_id FROM problem_tags WHERE problem_revision_id = ?").params(draft, source).update();
        }
        return draft;
    }

    private AdminProblemEditor save(UUID problem, UUID draft, DraftChanges changes) {
        try {
            saveContent(draft, changes.fields());
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException cause) {
                if (cause.getSQLState().startsWith("22")) {
                    throw new BadRequestException("The draft contains a value PostgreSQL cannot store");
                }
                if ("23503".equals(cause.getSQLState())) {
                    throw new ConflictException("The draft content is referenced by learner history");
                }
            }
            throw ex;
        }
        return reader.editor(problem);
    }

    private void saveContent(UUID draft, JsonNode fields) {
        sql.sql("""
            UPDATE problem_revisions SET
                title = CASE WHEN jsonb_exists(f, 'title') THEN f->>'title' ELSE title END,
                difficulty = coalesce(f->>'difficulty', difficulty),
                statement_markdown = CASE WHEN jsonb_exists(f, 'statementMarkdown') THEN f->>'statementMarkdown'
                    ELSE statement_markdown END,
                parameter_signature = CASE WHEN jsonb_exists(f, 'parameterSignature') THEN f->>'parameterSignature'
                    ELSE parameter_signature END,
                starter_code = CASE WHEN jsonb_exists(f, 'starterCode') THEN f->>'starterCode' ELSE starter_code END,
                reference_solution = CASE WHEN jsonb_exists(f, 'referenceSolution') THEN f->>'referenceSolution'
                    ELSE reference_solution END, updated_at = now()
            FROM (SELECT CAST(? AS jsonb) AS f) input WHERE id = ? AND status = 'DRAFT'
            """).params(fields.toString(), draft).update();
        if (fields.has("testCases")) {
            sql.sql("DELETE FROM test_cases WHERE problem_revision_id = ?").param(draft).update();
            sql.sql("""
                INSERT INTO test_cases (problem_revision_id, position, args, expected, description)
                SELECT ?, i, nullif(t->'args', 'null'::jsonb), t->'expected', t->>'description'
                FROM jsonb_array_elements(CAST(? AS jsonb)) WITH ORDINALITY AS tests(t, i)
                """).params(draft, fields.get("testCases").toString()).update();
        }
        if (fields.has("hints")) {
            sql.sql("DELETE FROM hints WHERE problem_revision_id = ?").param(draft).update();
            sql.sql("""
                INSERT INTO hints (problem_revision_id, position, text)
                SELECT ?, i, text FROM jsonb_array_elements_text(CAST(? AS jsonb)) WITH ORDINALITY AS hints(text, i)
                """).params(draft, fields.get("hints").toString()).update();
        }
        if (fields.has("tags")) {
            sql.sql("DELETE FROM problem_tags WHERE problem_revision_id = ?").param(draft).update();
            for (JsonNode tag : fields.get("tags")) {
                sql.sql("INSERT INTO tags (name) VALUES (?) ON CONFLICT (name) DO NOTHING")
                    .param(tag.stringValue()).update();
                sql.sql("INSERT INTO problem_tags (problem_revision_id, tag_id) SELECT ?, id FROM tags WHERE name = ?")
                    .params(draft, tag.stringValue()).update();
            }
        }
    }
}
