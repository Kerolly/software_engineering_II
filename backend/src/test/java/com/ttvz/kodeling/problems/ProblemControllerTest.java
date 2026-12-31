package com.ttvz.kodeling.problems;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = "FIREBASE_PROJECT_ID=demo-kodeling")
@Transactional
class ProblemControllerTest {
    private static final String PATH = "/api/v1/problems";
    private static final String PROBLEMS = "$.items[0].sectors[0].problems";
    private static final String FIRST = PROBLEMS + "[0]";

    private final JdbcTemplate db;
    private final MockMvc mvc;
    private final String subject = UUID.randomUUID().toString();
    private UUID user;
    private UUID language;
    private UUID stage;
    private UUID sector;

    @Autowired
    ProblemControllerTest(JdbcTemplate db, WebApplicationContext context) {
        this.db = db;
        this.mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @BeforeEach
    void createCurriculumAndUser() {
        user = user(subject);
        language = id("SELECT id FROM languages WHERE code = 'PYTHON'");
        stage = stage(language, 1, "LIVE");
        sector = sector(stage, 1);
    }

    @Test
    void listsAnEmptyPageAndRequiresAuthentication() throws Exception {
        list("").andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(0)))
            .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(20))
            .andExpect(jsonPath("$.totalItems").value(0)).andExpect(jsonPath("$.totalPages").value(0));
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH + "/visible")).andExpect(status().isUnauthorized());
    }

    @Test
    void selectsOnlyPublishedContentAndNeverReturnsPrivateData() throws Exception {
        var current = problem(sector, 1, "visible", "Public title", "EASY");
        UUID draft = revision(current.id(), 2, "DRAFT", "private-draft-title", "HARD");
        tag(draft, "private-draft-tag");
        tag(current.revision(), "loops");
        tag(current.revision(), "basics");
        db.update("INSERT INTO hints (problem_revision_id, position, text) VALUES (?, 1, 'private-hint')",
            current.revision());
        db.update("UPDATE problem_revisions SET reference_solution = 'private-solution' WHERE id = ?",
            current.revision());
        list("").andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1))
            .andExpect(jsonPath("$.items[0].id").value(stage.toString()))
            .andExpect(jsonPath("$.items[0].language").value("PYTHON"))
            .andExpect(jsonPath("$.items[0].sectors[0].id").value(sector.toString()))
            .andExpect(jsonPath(FIRST + ".title").value("Public title"))
            .andExpect(jsonPath(FIRST + ".difficulty").value("EASY"))
            .andExpect(jsonPath(FIRST + ".tags", hasSize(2)))
            .andExpect(jsonPath(FIRST + ".tags[0]").value("basics"))
            .andExpect(jsonPath(FIRST + ".baseXp").value(10))
            .andExpect(jsonPath(FIRST + ".unlockMessage").value(nullValue()))
            .andExpect(jsonPath(FIRST + ".referenceSolution").doesNotExist())
            .andExpect(jsonPath(FIRST + ".hints").doesNotExist())
            .andExpect(content().string(not(containsString("private-"))));
        list("?tag=private-draft-tag").andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void detailReadsOnlyTheCurrentRevisionAndPreservesJsonValues() throws Exception {
        var current = problem(sector, 1, "sum", "Sum", "EASY");
        UUID draft = revision(current.id(), 2, "DRAFT", "private-title", "HARD");
        tag(draft, "private-tag");
        tag(current.revision(), "loops");
        db.update("""
            UPDATE problem_revisions SET statement_markdown = 'Add the values.', starter_code = 'def solve(a): pass',
                   reference_solution = 'private-solution' WHERE id = ?
            """, current.revision());
        db.update("""
            INSERT INTO test_cases (problem_revision_id, position, args, expected, description) VALUES
                (?, 2, '[]', 'null', 'Empty'), (?, 1, '[[1,2],true,"3",null]', '{"sum":3}', 'Mixed types'),
                (?, 1, '[]', '0', 'private-test')
            """, current.revision(), current.revision(), draft);
        db.update("INSERT INTO hints (problem_revision_id, position, text) VALUES (?, 1, 'private-draft')", draft);
        list("/sum").andExpect(status().isOk()).andExpect(jsonPath("$.hintCount").value(0));
        db.update("""
            INSERT INTO hints (problem_revision_id, position, text)
            VALUES (?, 1, 'private-hint-one'), (?, 2, 'private-hint-two')
            """, current.revision(), current.revision());
        list("/sum").andExpect(status().isOk()).andExpect(jsonPath("$.hintCount").value(2))
            .andExpect(jsonPath("$.title").value("Sum")).andExpect(jsonPath("$.language").value("PYTHON"))
            .andExpect(jsonPath("$.tags", hasSize(1))).andExpect(jsonPath("$.tags[0]").value("loops"))
            .andExpect(jsonPath("$.statementMarkdown").value("Add the values."))
            .andExpect(jsonPath("$.starterCode").value("def solve(a): pass"))
            .andExpect(jsonPath("$.testCases", hasSize(2)))
            .andExpect(jsonPath("$.testCases[0].position").value(1))
            .andExpect(jsonPath("$.testCases[0].description").value("Mixed types"))
            .andExpect(jsonPath("$.testCases[0].args[0][1]").value(2))
            .andExpect(jsonPath("$.testCases[0].args[1]").value(true))
            .andExpect(jsonPath("$.testCases[0].args[2]").value("3"))
            .andExpect(jsonPath("$.testCases[0].expected.sum").value(3))
            .andExpect(jsonPath("$.testCases[1].position").value(2))
            .andExpect(jsonPath("$.testCases[1].args", hasSize(0)))
            .andExpect(jsonPath("$.testCases[1].expected").value(nullValue()))
            .andExpect(content().string(not(containsString("private-"))));
    }

    @Test
    void excludesInvisibleCurriculumAndProblemsWithoutCurrentPublication() throws Exception {
        problem(sector, 1, "visible", "Visible", "EASY");
        for (String state : new String[]{"DRAFT", "ARCHIVED"}) {
            UUID hidden = stage(language, state.equals("DRAFT") ? 2 : 3, state);
            problem(sector(hidden, 1), 1, "stage-" + state.toLowerCase(), "Hidden", "EASY");
        }
        UUID archived = sector(stage, 2);
        db.update("UPDATE sectors SET archived_at = now() WHERE id = ?", archived);
        problem(archived, 1, "archived-sector", "Hidden", "EASY");
        for (int i = 2; i <= 3; i++) {
            UUID lang = id("""
                INSERT INTO languages (code, name, position, enabled, archived_at)
                VALUES (?, 'Hidden', ?, ?, CASE WHEN ? THEN now() END) RETURNING id
                """, "LANG" + i, i, i == 3, i == 3);
            problem(sector(stage(lang, 1, "LIVE"), 1), 1, "hidden-language-" + i, "Hidden", "EASY");
        }
        var hidden = problem(sector, 2, "archived-problem", "Hidden", "EASY");
        db.update("UPDATE problems SET status = 'ARCHIVED' WHERE id = ?", hidden.id());
        var draft = problem(sector, 3, "draft-problem", "Hidden", "EASY");
        db.update("UPDATE problems SET status = 'DRAFT' WHERE id = ?", draft.id());
        var previous = problem(sector, 4, "no-publication", "Hidden", "EASY");
        db.update("UPDATE problem_revisions SET status = 'SUPERSEDED' WHERE id = ?", previous.revision());
        list("").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath(FIRST + ".slug").value("visible"));
        for (String slug : new String[]{"missing", "draft-problem", "archived-problem", "no-publication",
            "stage-draft", "stage-archived", "archived-sector", "hidden-language-2", "hidden-language-3"}) {
            list("/" + slug).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://kodeling/errors/not-found"))
                .andExpect(jsonPath("$.title").value("Not found")).andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Problem not found"));
        }
    }

    @Test
    void combinesFiltersBeforeCountingAndTreatsSearchAsLiteralText() throws Exception {
        var target = problem(sector, 1, "first", "Count 50%_Now", "MEDIUM");
        tag(target.revision(), "loops");
        problem(sector, 2, "second", "Count 500Now", "HARD");
        String filters = "?stageId=" + stage + "&sectorId=" + sector
            + "&difficulty=MEDIUM&tag=loops&solved=false&locked=true&q=count";
        list(filters).andExpect(jsonPath("$.totalItems").value(1))
            .andExpect(jsonPath(FIRST + ".slug").value("first"));
        list("?q={q}", "%_nOw").andExpect(jsonPath("$.totalItems").value(1));
        list("?q=FiRsT").andExpect(jsonPath(FIRST + ".slug").value("first"));
        for (String filter : new String[]{"sectorId=" + UUID.randomUUID(), "stageId=" + UUID.randomUUID(),
            "tag=absent", "solved=true", "difficulty=EASY", "q=missing"}) {
            list("?" + filter).andExpect(jsonPath("$.totalItems").value(0));
        }
        list("?locked=false").andExpect(jsonPath("$.totalItems").value(0));
        db.update("UPDATE app_settings SET value = '0' WHERE key = 'mediumSolvesToUnlockHard'");
        list("?locked=false").andExpect(jsonPath("$.totalItems").value(1))
            .andExpect(jsonPath(FIRST + ".baseXp").value(40));
    }

    @Test
    void sortsInsideSectorsAndPaginatesProblemsWithStableTies() throws Exception {
        var first = problem(sector, 1, "first", "Beta", "MEDIUM");
        tag(first.revision(), "loops");
        tag(first.revision(), "arrays");
        problem(sector, 2, "second", "Alpha", "HARD");
        problem(sector, 3, "third", "Alpha", "EASY");
        problem(sector(stage, 2), 1, "next-sector", "AAA", "EASY");
        problem(sector(stage(language, 2, "LIVE"), 1), 1, "next-stage", "AAA", "EASY");

        list("?sort=title,asc&size=2").andExpect(jsonPath("$.totalItems").value(5))
            .andExpect(jsonPath("$.totalPages").value(3)).andExpect(jsonPath(PROBLEMS, hasSize(2)))
            .andExpect(jsonPath(FIRST + ".slug").value("second"))
            .andExpect(jsonPath(PROBLEMS + "[1].slug").value("third"));
        list("?sort=title,asc&page=1&size=2").andExpect(jsonPath(FIRST + ".slug").value("first"))
            .andExpect(jsonPath("$.items[0].sectors[1].problems[0].slug").value("next-sector"));
        list("?sort=title,asc&page=2&size=2").andExpect(jsonPath(FIRST + ".slug").value("next-stage"));
        list("?page=3&size=2").andExpect(jsonPath("$.items", hasSize(0))).andExpect(jsonPath("$.totalItems").value(5));
        list("").andExpect(jsonPath(FIRST + ".slug").value("first"));
        list("?sort=position,desc").andExpect(jsonPath(FIRST + ".slug").value("third"));
        list("?sort=difficulty,asc").andExpect(jsonPath(FIRST + ".slug").value("third"));
        list("?sort=baseXp,desc").andExpect(jsonPath(FIRST + ".slug").value("second"));
    }

    @Test
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    void unlocksMediumOnlyAfterTenDistinctAcceptedEasyProblemsForThisUser() throws Exception {
        problem(sector, 11, "target", "Target", "MEDIUM");
        var first = problem(sector, 1, "easy-1", "Easy", "EASY");
        submit(user, first, "ACCEPTED");
        for (int i = 2; i <= 9; i++) {
            submit(user, problem(sector, i, "easy-" + i, "Easy", "EASY"), "ACCEPTED");
        }
        var tenth = problem(sector, 10, "tenth", "Easy", "EASY");
        submit(user, first, "ACCEPTED");
        submit(user(UUID.randomUUID().toString()), tenth, "ACCEPTED");
        submit(user, tenth, "WRONG_ANSWER");

        String targetOnly = "?difficulty=MEDIUM&q=target";
        var listed = list(targetOnly).andExpect(jsonPath(FIRST + ".locked").value(true))
            .andExpect(jsonPath(FIRST + ".baseXp").value(20))
            .andExpect(jsonPath(FIRST + ".unlockMessage").value("Solve 1 more Easy problem to unlock."))
            .andReturn().getResponse().getContentAsString();
        String message = JsonPath.read(listed, FIRST + ".unlockMessage");
        list("/target").andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/problem-locked"))
            .andExpect(jsonPath("$.title").value("Problem locked")).andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.detail").value(message)).andExpect(jsonPath("$.*", hasSize(4)));
        submit(user, tenth, "ACCEPTED");
        list("/target").andExpect(status().isOk()).andExpect(jsonPath("$.locked").value(false))
            .andExpect(jsonPath("$.solved").value(false)).andExpect(jsonPath("$.slug").value("target"));
        list(targetOnly).andExpect(jsonPath(FIRST + ".slug").value("target"))
            .andExpect(jsonPath(FIRST + ".locked").value(false)).andExpect(jsonPath(FIRST + ".solved").value(false))
            .andExpect(jsonPath(FIRST + ".unlockMessage").value(nullValue()));
        list(targetOnly + "&locked=true").andExpect(jsonPath("$.totalItems").value(0));

        // A later publication changes today's difficulty, but preserves the earned Easy credit.
        db.update("UPDATE problem_revisions SET status = 'SUPERSEDED' WHERE id = ?", tenth.revision());
        revision(tenth.id(), 2, "PUBLISHED", "Reclassified", "MEDIUM");
        list(targetOnly).andExpect(jsonPath(FIRST + ".locked").value(false));
        list("?solved=true&difficulty=MEDIUM").andExpect(jsonPath("$.totalItems").value(1))
            .andExpect(jsonPath(FIRST + ".slug").value("tenth")).andExpect(jsonPath(FIRST + ".locked").value(false));
    }

    @Test
    void keepsAnAlreadySolvedMediumAccessibleBelowTheThreshold() throws Exception {
        var problem = problem(sector, 1, "already-solved", "Former Easy", "EASY");
        submit(user, problem, "ACCEPTED");
        db.update("UPDATE problem_revisions SET status = 'SUPERSEDED' WHERE id = ?", problem.revision());
        revision(problem.id(), 2, "PUBLISHED", "Now Medium", "MEDIUM");
        list("/already-solved").andExpect(status().isOk()).andExpect(jsonPath("$.solved").value(true))
            .andExpect(jsonPath("$.locked").value(false));
        list("?locked=false&solved=true").andExpect(jsonPath("$.totalItems").value(1))
            .andExpect(jsonPath(FIRST + ".title").value("Now Medium"))
            .andExpect(jsonPath(FIRST + ".solved").value(true)).andExpect(jsonPath(FIRST + ".locked").value(false));
    }

    @Test
    void appliesTheCurrentSettingsOnTheNextRequest() throws Exception {
        problem(sector, 1, "target", "Target", "MEDIUM");
        list("/target").andExpect(status().isForbidden());
        db.update("UPDATE app_settings SET value = '0' WHERE key = 'easySolvesToUnlockMedium'");
        db.update("UPDATE app_settings SET value = '25' WHERE key = 'mediumXp'");
        list("/target").andExpect(status().isOk()).andExpect(jsonPath("$.baseXp").value(25));
    }

    @Test
    void locksHardProblemsAndLaterStagesUntilTheSettingsAreMet() throws Exception {
        var first = problem(sector, 1, "easy", "Easy", "EASY");
        problem(sector, 2, "hard", "Hard", "HARD");
        problem(sector(stage(language, 2, "LIVE"), 1), 1, "later", "Later", "EASY");

        list("/hard").andExpect(status().isForbidden())
            .andExpect(jsonPath("$.detail").value("Solve 5 more Medium problems to unlock."));
        list("/later").andExpect(status().isForbidden())
            .andExpect(jsonPath("$.detail").value("Solve 2 more problems in Stage to unlock."));
        list("?locked=true").andExpect(jsonPath("$.totalItems").value(2));

        db.update("UPDATE app_settings SET value = '50' WHERE key = 'previousStageSolvedPercent'");
        db.update("UPDATE app_settings SET value = '0' WHERE key = 'mediumSolvesToUnlockHard'");
        submit(user, first, "ACCEPTED");
        list("/hard").andExpect(status().isOk());
        list("/later").andExpect(status().isOk());
    }

    @Test
    void revealsHintsInOrderAndShowsWhatASolveWouldStillGive() throws Exception {
        var target = problem(sector, 1, "target", "Target", "EASY");
        db.update("INSERT INTO hints (problem_revision_id, position, text) VALUES (?, 1, 'one'), (?, 2, 'two')",
            target.revision(), target.revision());

        list("/target").andExpect(jsonPath("$.revealedHints").value(0))
            .andExpect(jsonPath("$.xpAfterNextHint").value(7));
        reveal("target", 2).andExpect(status().isConflict());
        reveal("target", 3).andExpect(status().isNotFound());
        reveal("target", 1).andExpect(status().isOk()).andExpect(jsonPath("$.text").value("one"))
            .andExpect(jsonPath("$.xpIfSolved").value(7));
        reveal("target", 1).andExpect(jsonPath("$.xpIfSolved").value(7));
        reveal("target", 2).andExpect(jsonPath("$.text").value("two")).andExpect(jsonPath("$.xpIfSolved").value(5));
        list("/target").andExpect(jsonPath("$.revealedHints").value(2))
            .andExpect(jsonPath("$.xpAfterNextHint").value(nullValue()));
    }

    @Test
    void rejectsInvalidPagingSortingAndFilterValues() throws Exception {
        for (String query : new String[]{"size=0", "size=101", "page=-1", "sort=slug,desc", "sort=title",
            "sort=title,sideways", "sort=title,asc,desc", "stageId=bad", "difficulty=BAD", "locked=unknown"}) {
            list("?" + query).andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        }
    }

    @Test
    void answers400ToANulCharacterInAnyParameter() throws Exception {
        for (String parameter : new String[]{"q", "tag", "sort"}) {
            list("?" + parameter + "={value}", "a\0b").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://kodeling/errors/bad-request"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"languages", "stages", "sectors"})
    void archivingCurriculumHidesOnlyItsBranchAndPreservesEvaluatedResults(String level) throws Exception {
        var target = problem(sector, 1, "target", "Target", "EASY");
        UUID test = id("""
            INSERT INTO test_cases (problem_revision_id, position, args, expected, description)
            VALUES (?, 1, '[1]', '1', 'Historical test') RETURNING id
            """, target.revision());
        submit(user, target, "ACCEPTED");
        UUID submission = id("SELECT id FROM submissions WHERE problem_revision_id = ?", target.revision());
        UUID result = id("""
            INSERT INTO test_results (submission_id, problem_revision_id, test_case_id, test_index, status)
            VALUES (?, ?, ?, 1, 'PASSED') RETURNING id
            """, submission, target.revision(), test);

        UUID neighborSector = switch (level) {
            case "languages" -> {
                UUID neighbor = id("INSERT INTO languages (code, name, position, enabled) "
                    + "VALUES ('OTHER', 'Other', 2, true) RETURNING id");
                yield sector(stage(neighbor, 1, "LIVE"), 1);
            }
            case "stages" -> sector(stage(language, 2, "LIVE"), 1);
            default -> sector(stage, 2);
        };
        problem(neighborSector, 1, "neighbor", "Neighbor", "EASY");
        list("/target").andExpect(status().isOk()).andExpect(jsonPath("$.solved").value(true));
        list("").andExpect(jsonPath("$.totalItems").value(2));
        String admin = UUID.randomUUID().toString();
        db.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", user(admin));
        UUID parent = switch (level) {
            case "languages" -> language;
            case "stages" -> stage;
            default -> sector;
        };
        mvc.perform(delete("/api/v1/admin/" + level + "/" + parent)
            .with(jwt().jwt(t -> t.subject(admin).claim("email", "test@example.com"))))
            .andExpect(status().isNoContent());

        list("").andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath(FIRST + ".slug").value("neighbor"));
        list("/target").andExpect(status().isNotFound());
        list("/neighbor").andExpect(status().isOk());
        assertThat(id("""
            SELECT s.problem_revision_id FROM submissions s
            JOIN test_results r ON r.submission_id = s.id
            WHERE s.id = ? AND s.problem_id = ? AND s.status = 'ACCEPTED' AND r.id = ?
              AND r.problem_revision_id = s.problem_revision_id AND r.test_case_id = ?
              AND r.test_index = 1 AND r.status = 'PASSED'
            """, submission, target.id(), result, test)).isEqualTo(target.revision());
        assertThat(db.queryForObject("SELECT status FROM problems WHERE id = ?", String.class, target.id()))
            .isEqualTo("PUBLISHED");
    }

    private ResultActions list(String query, Object... variables) throws Exception {
        return mvc.perform(get(PATH + query, variables).with(jwt().jwt(token -> token.subject(subject))));
    }

    private ResultActions reveal(String slug, int position) throws Exception {
        return mvc.perform(post(PATH + "/" + slug + "/hints/" + position + "/reveal")
            .with(jwt().jwt(token -> token.subject(subject))));
    }

    private UUID id(String sql, Object... args) {
        return db.queryForObject(sql, UUID.class, args);
    }

    private UUID user(String authSubject) {
        return id("INSERT INTO users (auth_subject, email, display_name) VALUES (?, 'test@example.com', 'Test User') "
            + "RETURNING id", authSubject);
    }

    private UUID stage(UUID lang, int pos, String state) {
        return id("INSERT INTO stages (language_id, name, position, status) VALUES (?, 'Stage', ?, ?) RETURNING id",
            lang, pos, state);
    }

    private UUID sector(UUID parent, int pos) {
        return id("INSERT INTO sectors (stage_id, name, position) VALUES (?, 'Sector', ?) RETURNING id", parent, pos);
    }

    private Problem problem(UUID parent, int pos, String slug, String title, String difficulty) {
        UUID problemId = id("""
            INSERT INTO problems (sector_id, position, slug, status) VALUES (?, ?, ?, 'PUBLISHED') RETURNING id
            """, parent, pos, slug);
        return new Problem(problemId, revision(problemId, 1, "PUBLISHED", title, difficulty));
    }

    private UUID revision(UUID problem, int number, String state, String title, String difficulty) {
        return id("""
            INSERT INTO problem_revisions (problem_id, revision_number, status, title, difficulty, published_at)
            VALUES (?, ?, ?, ?, ?, CASE WHEN ? = 'PUBLISHED' THEN now() END) RETURNING id
            """, problem, number, state, title, difficulty, state);
    }

    private void tag(UUID revision, String name) {
        UUID tag = id("INSERT INTO tags (name) VALUES (?) RETURNING id", name);
        db.update("INSERT INTO problem_tags (problem_revision_id, tag_id) VALUES (?, ?)", revision, tag);
    }

    private void submit(UUID learner, Problem problem, String verdict) {
        db.update("""
            INSERT INTO submissions (user_id, problem_id, problem_revision_id, language, code, status,
                                     tests_total, tests_passed, finished_at)
            VALUES (?, ?, ?, 'PYTHON', 'fixture', ?, 1, ?, now())
            """, learner, problem.id(), problem.revision(), verdict, verdict.equals("ACCEPTED") ? 1 : 0);
    }

    private record Problem(UUID id, UUID revision) {
    }
}
