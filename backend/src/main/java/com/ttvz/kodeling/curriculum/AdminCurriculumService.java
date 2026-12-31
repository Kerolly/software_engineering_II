package com.ttvz.kodeling.curriculum;

import com.ttvz.kodeling.common.exception.ConflictException;
import com.ttvz.kodeling.common.exception.ResourceNotFoundException;
import com.ttvz.kodeling.curriculum.CurriculumDtos.CreateLanguage;
import com.ttvz.kodeling.curriculum.CurriculumDtos.CurriculumTree;
import com.ttvz.kodeling.curriculum.CurriculumDtos.LanguageBranch;
import com.ttvz.kodeling.curriculum.CurriculumDtos.StageBranch;
import com.ttvz.kodeling.curriculum.CurriculumDtos.Language;
import com.ttvz.kodeling.curriculum.CurriculumDtos.Sector;
import com.ttvz.kodeling.curriculum.CurriculumDtos.Stage;
import com.ttvz.kodeling.curriculum.CurriculumDtos.StageStatus;
import com.ttvz.kodeling.curriculum.CurriculumDtos.UpdateLanguage;
import com.ttvz.kodeling.curriculum.CurriculumDtos.UpdateStage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class AdminCurriculumService {
    enum Group {
        LANGUAGES("languages", "true", "archived_at IS NULL"),
        STAGES("stages", "language_id = :parent", "status <> 'ARCHIVED'"),
        SECTORS("sectors", "stage_id = :parent", "archived_at IS NULL");

        final String table;
        final String siblings;
        final String active;

        Group(String table, String siblings, String active) {
            this.table = table;
            this.siblings = siblings;
            this.active = active;
        }
    }

    private record Slot(UUID id, int position) {
    }

    private final JdbcClient sql;
    private final JdbcTemplate jdbc;

    AdminCurriculumService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.sql = JdbcClient.create(jdbc);
    }

    // One writer for the low-volume curriculum editor. This also protects empty groups and
    // serializes an ancestor archive with a descendant write. Ordinary catalog reads can continue.
    private void lockCurriculum() {
        jdbc.execute("LOCK TABLE languages IN SHARE ROW EXCLUSIVE MODE");
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CurriculumTree tree() {
        Map<UUID, List<Sector>> sectors = sql.sql("SELECT * FROM sectors ORDER BY position")
            .query(Sector.class).list().stream().collect(Collectors.groupingBy(Sector::stageId));
        Map<UUID, List<StageBranch>> stages = sql.sql("SELECT * FROM stages ORDER BY position")
            .query(Stage.class).list().stream()
            .map(stage -> new StageBranch(stage, sectors.getOrDefault(stage.id(), List.of())))
            .collect(Collectors.groupingBy(branch -> branch.stage().languageId()));
        return new CurriculumTree(sql.sql("SELECT * FROM languages ORDER BY position").query(Language.class)
            .list().stream()
            .map(language -> new LanguageBranch(language, stages.getOrDefault(language.id(), List.of())))
            .toList());
    }

    public Language createLanguage(CreateLanguage request) {
        lockCurriculum();
        return sql.sql("""
            INSERT INTO languages (code, name, enabled, position)
            SELECT ?, ?, ?, coalesce(max(position)::bigint, 0) + 1 FROM languages
            ON CONFLICT (code) DO NOTHING RETURNING *
            """).params(request.code(), request.name(), Boolean.TRUE.equals(request.enabled())).query(Language.class)
            .optional().orElseThrow(() -> new ConflictException("Language code is already in use"));
    }

    public Stage createStage(UUID languageId, String name) {
        lockCurriculum();
        requireActive(language(languageId));
        return sql.sql("""
            INSERT INTO stages (language_id, name, position)
            SELECT :id, :name, coalesce(max(position)::bigint, 0) + 1 FROM stages WHERE language_id = :id
            RETURNING *
            """).param("id", languageId).param("name", name).query(Stage.class).single();
    }

    public Sector createSector(UUID stageId, String name) {
        lockCurriculum();
        requireActive(stage(stageId));
        return sql.sql("""
            INSERT INTO sectors (stage_id, name, position)
            SELECT :id, :name, coalesce(max(position)::bigint, 0) + 1 FROM sectors WHERE stage_id = :id
            RETURNING *
            """).param("id", stageId).param("name", name).query(Sector.class).single();
    }

    public Language updateLanguage(UUID id, UpdateLanguage request) {
        lockCurriculum();
        requireActive(language(id));
        return sql.sql("UPDATE languages SET name = coalesce(?, name), enabled = coalesce(?, enabled) "
            + "WHERE id = ? RETURNING *").param(1, request.name()).param(2, request.enabled()).param(3, id)
            .query(Language.class).single();
    }

    public Stage updateStage(UUID id, UpdateStage request) {
        lockCurriculum();
        requireActive(stage(id));
        return sql.sql("UPDATE stages SET name = coalesce(?, name), status = coalesce(?, status) "
            + "WHERE id = ? RETURNING *").param(1, request.name())
            .param(2, request.status() == null ? null : request.status().name()).param(3, id)
            .query(Stage.class).single();
    }

    public Sector updateSector(UUID id, String name) {
        lockCurriculum();
        Sector sector = sector(id);
        requireUnarchived(sector.archivedAt() != null);
        requireActive(stage(sector.stageId()));
        return sql.sql("UPDATE sectors SET name = ? WHERE id = ? RETURNING *")
            .params(name, id).query(Sector.class).single();
    }

    public void reorder(Group group, UUID parent, List<UUID> orderedIds) {
        lockCurriculum();
        switch (group) {
            case STAGES -> requireActive(language(parent));
            case SECTORS -> requireActive(stage(parent));
            case LANGUAGES -> { }
        }
        var query = sql.sql("SELECT id, position FROM " + group.table + " WHERE " + group.siblings
            + " AND " + group.active + " ORDER BY position");
        if (group != Group.LANGUAGES) {
            query = query.param("parent", parent);
        }
        List<Slot> slots = query.query(Slot.class).list();
        var members = new HashSet<>(orderedIds);
        if (slots.size() != orderedIds.size() || slots.stream().anyMatch(slot -> !members.contains(slot.id()))) {
            throw new ConflictException("Order must contain every unarchived member of this group");
        }
        List<Object[]> changes = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            if (!slots.get(i).id().equals(orderedIds.get(i))) {
                changes.add(new Object[]{slots.get(i).position(), orderedIds.get(i)});
            }
        }
        if (changes.isEmpty()) {
            return;
        }
        String constraint = "uq_" + group.table + "_position";
        jdbc.execute("SET CONSTRAINTS " + constraint + " DEFERRED");
        jdbc.batchUpdate("UPDATE " + group.table + " SET position = ? WHERE id = ?", changes);
        jdbc.execute("SET CONSTRAINTS " + constraint + " IMMEDIATE");
    }

    public void archiveLanguage(UUID id) {
        lockCurriculum();
        if (language(id).archivedAt() == null) {
            jdbc.update("UPDATE languages SET archived_at = CURRENT_TIMESTAMP WHERE id = ?", id);
        }
    }

    public void archiveStage(UUID id) {
        lockCurriculum();
        Stage stage = stage(id);
        if (stage.status() != StageStatus.ARCHIVED) {
            requireActive(language(stage.languageId()));
            jdbc.update("UPDATE stages SET status = 'ARCHIVED' WHERE id = ?", id);
        }
    }

    public void archiveSector(UUID id) {
        lockCurriculum();
        Sector sector = sector(id);
        if (sector.archivedAt() == null) {
            requireActive(stage(sector.stageId()));
            jdbc.update("UPDATE sectors SET archived_at = CURRENT_TIMESTAMP WHERE id = ?", id);
        }
    }

    private Language language(UUID id) {
        return sql.sql("SELECT * FROM languages WHERE id = ?").param(id).query(Language.class).optional()
            .orElseThrow(() -> new ResourceNotFoundException("Language not found"));
    }

    private Stage stage(UUID id) {
        return sql.sql("SELECT * FROM stages WHERE id = ?").param(id).query(Stage.class).optional()
            .orElseThrow(() -> new ResourceNotFoundException("Stage not found"));
    }

    private Sector sector(UUID id) {
        return sql.sql("SELECT * FROM sectors WHERE id = ?").param(id).query(Sector.class).optional()
            .orElseThrow(() -> new ResourceNotFoundException("Sector not found"));
    }

    private void requireActive(Stage stage) {
        requireUnarchived(stage.status() == StageStatus.ARCHIVED);
        requireActive(language(stage.languageId()));
    }

    private void requireActive(Language language) {
        requireUnarchived(language.archivedAt() != null);
    }

    private void requireUnarchived(boolean archived) {
        if (archived) {
            throw new ConflictException("The curriculum resource or its parent is archived");
        }
    }
}
