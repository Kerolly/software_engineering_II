package com.ttvz.kodeling.problems;

import com.ttvz.kodeling.problems.dto.ProblemResponse.TestCase;
import com.ttvz.kodeling.settings.IntegerSetting;
import com.ttvz.kodeling.settings.SettingsReader;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

@Repository
class ProblemReadRepository {
    // The difficulty is the one of the revision that was solved, so reclassifying keeps earned credit.
    private static final String SOLVED = """
        SELECT count(DISTINCT s.problem_id)
        FROM submissions s
        JOIN problem_revisions evaluated ON evaluated.id = s.problem_revision_id
        WHERE s.user_id = :userId AND s.status = 'ACCEPTED' AND evaluated.difficulty = :difficulty
        """;

    private static final String STAGES = """
        SELECT st.id, st.name, l.id AS language_id, count(p.id) AS total,
               count(p.id) FILTER (WHERE EXISTS (SELECT 1 FROM submissions s WHERE s.user_id = :userId
                   AND s.problem_id = p.id AND s.status = 'ACCEPTED')) AS solved,
               EXISTS (SELECT 1 FROM user_stage_unlocks u WHERE u.user_id = :userId AND u.stage_id = st.id)
                   AS recorded
        FROM stages st
        JOIN languages l ON l.id = st.language_id
        LEFT JOIN sectors sec ON sec.stage_id = st.id AND sec.archived_at IS NULL
        LEFT JOIN problems p ON p.sector_id = sec.id AND p.status = 'PUBLISHED' AND EXISTS (
            SELECT 1 FROM problem_revisions r WHERE r.problem_id = p.id AND r.status = 'PUBLISHED')
        WHERE st.status = 'LIVE' AND l.enabled AND l.archived_at IS NULL
        GROUP BY st.id, l.id
        ORDER BY l.position, st.position
        """;

    // Positions, not hint ids: a new revision has new hints, and the earlier reveals still count.
    private static final String REVEALED = """
        SELECT count(DISTINCT h.position)
        FROM hint_reveals hr
        JOIN hints h ON h.id = hr.hint_id
        JOIN problem_revisions r ON r.id = h.problem_revision_id
        WHERE hr.user_id = :userId AND r.problem_id = (SELECT problem_id FROM problem_revisions
            WHERE id = :revisionId)
        """;

    // Both queries start from one row per problem. Tags and submissions only qualify rows.
    private static final String CATALOG = """
        WITH published AS (
            SELECT l.position AS language_position, l.code AS language,
                   st.id AS stage_id, st.position AS stage_position, st.name AS stage_name,
                   sec.id AS sector_id, sec.position AS sector_position, sec.name AS sector_name,
                   p.id, p.slug, p.position, r.id AS revision_id, r.title, r.difficulty,
                   CASE r.difficulty WHEN 'EASY' THEN :easyXp WHEN 'MEDIUM' THEN :mediumXp
                        WHEN 'HARD' THEN :hardXp END AS base_xp,
                   EXISTS (SELECT 1 FROM submissions s WHERE s.user_id = :userId
                           AND s.problem_id = p.id AND s.status = 'ACCEPTED') AS solved
            FROM problems p
            JOIN problem_revisions r ON r.problem_id = p.id AND r.status = 'PUBLISHED'
            JOIN sectors sec ON sec.id = p.sector_id
            JOIN stages st ON st.id = sec.stage_id
            JOIN languages l ON l.id = st.language_id
            WHERE p.status = 'PUBLISHED' AND l.enabled AND l.archived_at IS NULL
              AND st.status = 'LIVE' AND sec.archived_at IS NULL
        ), progress AS (
            SELECT published.*, (NOT solved AND (stage_id NOT IN (:openStages)
                OR (difficulty = 'MEDIUM' AND :remainingEasy > 0)
                OR (difficulty = 'HARD' AND :remainingMedium > 0))) AS locked
            FROM published
        )
        """;

    private static final String FILTERED = CATALOG + """
        , filtered AS (
            SELECT * FROM progress
            WHERE (CAST(:stageId AS uuid) IS NULL OR stage_id = :stageId)
              AND (CAST(:sectorId AS uuid) IS NULL OR sector_id = :sectorId)
              AND (CAST(:difficulty AS text) IS NULL OR difficulty = :difficulty)
              AND (CAST(:tag AS text) IS NULL OR EXISTS (
                  SELECT 1 FROM problem_tags pt JOIN tags t ON t.id = pt.tag_id
                  WHERE pt.problem_revision_id = progress.revision_id AND t.name = :tag))
              AND (:q = '' OR strpos(lower(title), lower(:q)) > 0 OR strpos(lower(slug), lower(:q)) > 0)
              AND (CAST(:solved AS boolean) IS NULL OR solved = :solved)
              AND (CAST(:locked AS boolean) IS NULL OR locked = :locked)
        )
        """;

    private static final String SELECT_WITH_TAGS = """
        SELECT catalog.*, ARRAY(
            SELECT t.name FROM problem_tags pt JOIN tags t ON t.id = pt.tag_id
            WHERE pt.problem_revision_id = catalog.revision_id ORDER BY t.name
        ) AS tags
        """;

    private final NamedParameterJdbcTemplate jdbc;
    private final SettingsReader settings;
    private final ObjectReader argsReader;
    private final ObjectReader expectedReader;

    ProblemReadRepository(NamedParameterJdbcTemplate jdbc, SettingsReader settings, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.argsReader = mapper.readerForListOf(Object.class).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        this.expectedReader = mapper.readerFor(Object.class).with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    long countSolved(UUID userId, ProblemDifficulty difficulty) {
        return jdbc.queryForObject(SOLVED, new MapSqlParameterSource("userId", userId)
            .addValue("difficulty", difficulty.name()), Long.class);
    }

    List<StageProgress> stages(UUID userId) {
        return jdbc.query(STAGES, new MapSqlParameterSource("userId", userId), (rs, index) -> new StageProgress(
            rs.getObject("id", UUID.class), rs.getString("name"), rs.getObject("language_id", UUID.class),
            rs.getLong("total"), rs.getLong("solved"), rs.getBoolean("recorded")));
    }

    int revealedHints(UUID userId, UUID revisionId) {
        return jdbc.queryForObject(REVEALED, new MapSqlParameterSource("userId", userId)
            .addValue("revisionId", revisionId), Integer.class);
    }

    Optional<String> hint(UUID revisionId, int position) {
        return jdbc.query("SELECT coalesce(text, '') FROM hints "
                + "WHERE problem_revision_id = :revisionId AND position = :position",
            new MapSqlParameterSource("revisionId", revisionId).addValue("position", position),
            (rs, index) -> rs.getString(1)).stream().findFirst();
    }

    void reveal(UUID userId, UUID revisionId, int position) {
        jdbc.update("""
            INSERT INTO hint_reveals (user_id, hint_id)
            SELECT :userId, id FROM hints WHERE problem_revision_id = :revisionId AND position = :position
            ON CONFLICT (user_id, hint_id) DO NOTHING
            """, new MapSqlParameterSource("userId", userId).addValue("revisionId", revisionId)
                .addValue("position", position));
    }

    private MapSqlParameterSource accessParameters(UUID userId, Access access) {
        var open = new ArrayList<>(access.openStages());
        // IN () is not valid SQL; this id matches no stage.
        open.add(new UUID(0, 0));
        return new MapSqlParameterSource("userId", userId)
            .addValue("easyXp", settings.getInt(IntegerSetting.EASY_XP))
            .addValue("mediumXp", settings.getInt(IntegerSetting.MEDIUM_XP))
            .addValue("hardXp", settings.getInt(IntegerSetting.HARD_XP))
            .addValue("openStages", open)
            .addValue("remainingEasy", access.remainingEasy())
            .addValue("remainingMedium", access.remainingMedium());
    }

    private MapSqlParameterSource parameters(UUID userId, ProblemListQuery query, Access access) {
        return accessParameters(userId, access)
            .addValue("stageId", query.stageId()).addValue("sectorId", query.sectorId())
            .addValue("difficulty", query.difficulty() == null ? null : query.difficulty().name())
            .addValue("tag", query.tag()).addValue("q", query.q())
            .addValue("solved", query.solved()).addValue("locked", query.locked())
            .addValue("size", query.size())
            .addValue("offset", (long) query.page() * query.size());
    }

    Matches find(UUID userId, ProblemListQuery query, Access access) {
        String order = query.orderBy();
        var params = parameters(userId, query, access);
        long total = jdbc.queryForObject(FILTERED + "SELECT count(*) FROM filtered", params, Long.class);
        if ((long) query.page() * query.size() >= total) {
            return new Matches(total, List.of());
        }
        String sql = FILTERED + SELECT_WITH_TAGS + """
            FROM filtered catalog
            ORDER BY language_position, stage_position, sector_position, %s, position, id
            LIMIT :size OFFSET :offset
            """.formatted(order);
        return new Matches(total, jdbc.query(sql, params, (rs, index) -> readRow(rs)));
    }

    Optional<Row> findBySlug(UUID userId, String slug, Access access) {
        var params = accessParameters(userId, access).addValue("slug", slug);
        return jdbc.query(CATALOG + SELECT_WITH_TAGS + "FROM progress catalog WHERE slug = :slug",
            params, (rs, index) -> readRow(rs)).stream().findFirst();
    }

    Content content(UUID revisionId) {
        return jdbc.queryForObject("""
            SELECT statement_markdown, starter_code,
                   (SELECT count(*) FROM hints WHERE problem_revision_id = :revisionId) AS hint_count
            FROM problem_revisions WHERE id = :revisionId
            """, new MapSqlParameterSource("revisionId", revisionId), (rs, index) ->
            new Content(rs.getString("statement_markdown"), rs.getString("starter_code"), rs.getInt("hint_count")));
    }

    List<TestCase> tests(UUID revisionId) {
        return jdbc.query("""
            SELECT position, args, expected, description FROM test_cases
            WHERE problem_revision_id = :revisionId ORDER BY position
            """, new MapSqlParameterSource("revisionId", revisionId), (rs, index) -> {
                String args = rs.getString("args");
                String expected = rs.getString("expected");
                return new TestCase(rs.getInt("position"), args == null ? null : argsReader.readValue(args),
                    expected == null ? null : expectedReader.readValue(expected), rs.getString("description"));
            });
    }

    record StageProgress(UUID id, String name, UUID languageId, long total, long solved, boolean recorded) {
    }

    record Content(String statement, String starterCode, int hintCount) {
    }

    private static Row readRow(ResultSet rs) throws SQLException {
        return new Row(
            rs.getObject("revision_id", UUID.class),
            new Stage(rs.getObject("stage_id", UUID.class), rs.getString("stage_name"),
                rs.getInt("stage_position"), rs.getString("language")),
            new Sector(rs.getObject("sector_id", UUID.class), rs.getString("sector_name"),
                rs.getInt("sector_position")),
            rs.getString("slug"), rs.getString("title"), rs.getInt("position"),
            ProblemDifficulty.valueOf(rs.getString("difficulty")), rs.getInt("base_xp"),
            List.of((String[]) rs.getArray("tags").getArray()), rs.getBoolean("solved"), rs.getBoolean("locked"));
    }

    record Stage(UUID id, String name, int position, String language) {
    }

    record Sector(UUID id, String name, int position) {
    }

    record Row(UUID revisionId, Stage stage, Sector sector, String slug, String title, int position,
               ProblemDifficulty difficulty,
               int baseXp, List<String> tags, boolean solved, boolean locked) {
    }

    record Matches(long total, List<Row> rows) {
    }
}
