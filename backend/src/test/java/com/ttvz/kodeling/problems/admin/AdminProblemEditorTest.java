package com.ttvz.kodeling.problems.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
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
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = "FIREBASE_PROJECT_ID=demo-kodeling")
@Transactional
class AdminProblemEditorTest {
    private static final String ADMIN = "/api/v1/admin/problems";
    private static final String PUBLIC = "/api/v1/problems";
    private static final String TREE = "/api/v1/admin/curriculum";
    private final String admin = UUID.randomUUID().toString();
    private final String learner = UUID.randomUUID().toString();
    private final JdbcTemplate db;
    private final MockMvc mvc;
    private UUID user;
    private UUID stage;
    private UUID sector;
    private UUID otherStage;
    private UUID otherSector;

    @Autowired
    AdminProblemEditorTest(JdbcTemplate db, WebApplicationContext context) {
        this.db = db;
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @BeforeEach
    void fixtures() {
        db.update("INSERT INTO users (auth_subject, email, display_name, role) VALUES (?, 'a@test', 'Admin', 'ADMIN')",
            admin);
        user = id("INSERT INTO users (auth_subject, email, display_name) VALUES (?, 'u@test', 'User') RETURNING id",
            learner);
        stage = id("""
            INSERT INTO stages (language_id, name, position, status)
            SELECT id, 'Live', 1, 'LIVE' FROM languages WHERE code = 'PYTHON' RETURNING id
            """);
        sector = id("INSERT INTO sectors (stage_id, name, position) VALUES (?, 'Basics', 1) RETURNING id", stage);
        UUID disabled = id("INSERT INTO languages(code, name, position) VALUES ('NEW', 'Disabled', 2) RETURNING id");
        otherStage = id("INSERT INTO stages (language_id, name, position) VALUES (?, 'Draft', 2) RETURNING id",
            disabled);
        otherSector = id("INSERT INTO sectors (stage_id, name, position) VALUES (?, 'Other', 2) RETURNING id",
            otherStage);
        db.update("INSERT INTO stages (language_id, name, position) VALUES (?, 'Empty', 1)", disabled);
    }

    @Test
    void limitsNumbersAndTagsBeforeReplacingDraftFields() throws Exception {
        String tag = "a".repeat(64);
        String draft = """
            {"sectorId":"%s","title":"Original","tags":["%s"],
             "testCases":[{"args":[{"n":1e399}],"expected":1e-399}]}
            """.formatted(sector, tag);
        var created = admin(post(ADMIN), draft).andExpect(status().isCreated()).andReturn().getResponse();
        String path = created.getHeader("Location");
        String before = admin(get(path)).andReturn().getResponse().getContentAsString();
        for (String change : List.of("\"tags\":[\"" + tag + "a\"]",
            "\"testCases\":[{\"args\":[{\"n\":[1e400]}]}]", "\"testCases\":[{\"expected\":{\"n\":1e-400}}]",
            "\"testCases\":[{\"expected\":" + "9".repeat(401) + "}]")) {
            admin(patch(path), "{\"title\":\"Changed\"," + change + "}").andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            admin(get(path)).andExpect(content().string(before));
        }
    }

    @Test
    void readsOrderedCurriculumIncludingDisabledDraftAndEmptyBranches() throws Exception {
        db.update("INSERT INTO sectors (stage_id, name, position) VALUES (?, 'Earlier', 1)", otherStage);
        admin(get(TREE)).andExpect(status().isOk())
            .andExpect(jsonPath("$.languages[0].language.code").value("PYTHON"))
            .andExpect(jsonPath("$.languages[1].language.enabled").value(false))
            .andExpect(jsonPath("$.languages[1].stages[0].sectors", hasSize(0)))
            .andExpect(jsonPath("$.languages[1].stages[1].stage.status").value("DRAFT"))
            .andExpect(jsonPath("$.languages[1].stages[1].sectors[0].name").value("Earlier"))
            .andExpect(jsonPath("$.languages[1].stages[1].sectors[1].id").value(otherSector.toString()));
    }

    @Test
    void createsIncompleteDraftAndKeepsAllEditorRoutesAdminOnly() throws Exception {
        var created = admin(post(ADMIN), "{\"sectorId\":\"" + sector + "\"}").andExpect(status().isCreated())
            .andExpect(jsonPath("$.problem.status").value("DRAFT")).andExpect(jsonPath("$.problem.position").value(1))
            .andExpect(jsonPath("$.problem.difficulty").value("EASY")).andExpect(jsonPath("$.testCases", hasSize(0)))
            .andReturn().getResponse();
        String path = ADMIN + "/" + JsonPath.<String>read(created.getContentAsString(), "$.problem.id");
        assertThat(created.getHeader("Location")).isEqualTo(path);
        admin(patch(path), """
            {"slug":"draft-only","referenceSolution":"private draft","hints":[null],"testCases":[{},{"expected":null}]}
            """).andExpect(status().isOk()).andExpect(jsonPath("$.testCases", hasSize(2)));
        for (var request : List.of(get(path), patch(path), delete(path), get(ADMIN), post(ADMIN), get(TREE))) {
            mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
            mvc.perform(request.with(jwt().jwt(t -> t.subject(learner)))).andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
        learner("").andExpect(jsonPath("$.totalItems").value(0));
        learner("/draft-only").andExpect(status().isNotFound());
        admin(get(path)).andExpect(jsonPath("$.referenceSolution").value("private draft"))
            .andExpect(jsonPath("$.testCases[0].expected").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.testCases[1].expected").hasJsonPath());
        admin(get(ADMIN + "?status=DRAFT")).andExpect(jsonPath("$.totalItems").value(1))
            .andExpect(jsonPath("$.items[0].referenceSolution").doesNotExist());
        for (String invalid : List.of("{}", "{\"position\":0}", "{\"slug\":\"Bad Slug\"}", "{\"status\":\"PUBLISHED\"}",
            "{\"testCases\":[{\"args\":{}}]}", "{\"hints\":[\"1\",\"2\",\"3\",\"4\"]}")) {
            admin(patch(path), invalid).andExpect(status().isBadRequest());
        }
        admin(patch(path), "{\"stageId\":\"" + otherStage + "\"}").andExpect(status().isBadRequest());
        admin(post(ADMIN), "{\"sectorId\":\"" + sector + "\",\"slug\":\"draft-only\"}")
            .andExpect(status().isConflict());
        admin(get(ADMIN + "?status=LIVE")).andExpect(status().isBadRequest());
        admin(get(ADMIN + "?size=101")).andExpect(status().isBadRequest());
        admin(delete(path)).andExpect(status().isNoContent());
        admin(delete(path)).andExpect(status().isNoContent());
        admin(patch(path), "{\"title\":\"Closed\"}").andExpect(status().isConflict());
        admin(get(ADMIN + "?status=DRAFT")).andExpect(jsonPath("$.totalItems").value(0));
        admin(get(ADMIN + "?status=ARCHIVED")).andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void editsAnExistingDraftWithoutPlacementAndCanClearItsProposedSlug() throws Exception {
        UUID problem = id("INSERT INTO problems (sector_id, slug, position, status) "
            + "VALUES (?, 'existing', 1, 'PUBLISHED') RETURNING id", sector);
        db.update("INSERT INTO problem_revisions (problem_id, revision_number, status, title, published_at) "
            + "VALUES (?, 1, 'PUBLISHED', 'Original', now())", problem);
        UUID draft = id("INSERT INTO problem_revisions (problem_id, revision_number, title) "
            + "VALUES (?, 2, 'Pending') RETURNING id", problem);
        String path = ADMIN + "/" + problem;
        admin(get(path)).andExpect(jsonPath("$.problem.slug").value("existing"))
            .andExpect(jsonPath("$.problem.title").value("Pending"));
        admin(patch(path), "{\"slug\":null,\"title\":null}").andExpect(status().isOk());
        admin(get(path)).andExpect(jsonPath("$.problem.revisionId").value(draft.toString()))
            .andExpect(jsonPath("$.problem.slug").value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$.problem.title").value(org.hamcrest.Matchers.nullValue()));
        learner("/existing").andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Original"));
    }

    @Test
    void savesTwiceOnOneDraftWhilePublishedCatalogAndEvaluatedSubmissionStayIntact() throws Exception {
        UUID problem = id("""
            INSERT INTO problems (sector_id, slug, position, status) VALUES (?, 'live', 1, 'PUBLISHED') RETURNING id
            """, sector);
        UUID published = id("""
            INSERT INTO problem_revisions (problem_id, revision_number, status, title, statement_markdown,
                parameter_signature, starter_code, reference_solution, published_at)
            VALUES (?, 1, 'PUBLISHED', 'Original', 'Statement', 'x', 'starter', 'private original', now()) RETURNING id
            """, problem);
        UUID test = id("""
            INSERT INTO test_cases (problem_revision_id, position, args, expected, description)
            VALUES (?, 1, '[1]', '2', 'Original test') RETURNING id
            """, published);
        db.update("INSERT INTO hints (problem_revision_id, position, text) VALUES (?, 1, 'Original hint')", published);
        UUID tag = id("INSERT INTO tags(name) VALUES ('original') RETURNING id");
        db.update("INSERT INTO problem_tags VALUES (?, ?)", published, tag);
        UUID submission = id("""
            INSERT INTO submissions (user_id, problem_id, problem_revision_id, language, code, status,
                tests_total, tests_passed, finished_at) VALUES (?, ?, ?, 'PYTHON', 'fixture', 'ACCEPTED', 1, 1, now())
            RETURNING id
            """, user, problem, published);
        UUID result = id("""
            INSERT INTO test_results
                (submission_id, problem_revision_id, test_case_id, test_index, status, actual_output)
            VALUES (?, ?, ?, 1, 'PASSED', '2') RETURNING id
            """, submission, published, test);

        String beforeList = learner("").andExpect(content().string(not(containsString("referenceSolution"))))
            .andReturn().getResponse().getContentAsString();
        String beforeDetail = learner("/live").andExpect(status().isOk())
            .andExpect(jsonPath("$.solved").value(true)).andExpect(jsonPath("$.referenceSolution").doesNotExist())
            .andExpect(content().string(not(containsString("private original"))))
            .andReturn().getResponse().getContentAsString();
        String path = ADMIN + "/" + problem;
        admin(get(path)).andExpect(jsonPath("$.problem.hasDraft").value(false));
        String first = admin(patch(path), """
            {"title":"First edit","slug":"proposed","stageId":"%s","sectorId":"%s","position":7}
            """.formatted(otherStage, otherSector)).andExpect(status().isOk())
            .andExpect(jsonPath("$.testCases[0].description").value("Original test"))
            .andExpect(jsonPath("$.hints[0]").value("Original hint")).andExpect(jsonPath("$.tags[0]").value("original"))
            .andExpect(jsonPath("$.referenceSolution").value("private original"))
            .andReturn().getResponse().getContentAsString();
        String draft = JsonPath.read(first, "$.problem.revisionId");
        assertThat(draft).isNotEqualTo(published.toString());
        admin(patch(path), """
            {"title":"Latest edit","difficulty":"HARD","statementMarkdown":"New statement","starterCode":"new starter",
             "referenceSolution":"private draft","testCases":[{"args":[4],"expected":6.1234567890123456789,
             "description":"New test"}],"hints":["New hint"],"tags":["new"]}
            """).andExpect(status().isOk());
        admin(get(path)).andExpect(jsonPath("$.problem.title").value("Latest edit"))
            .andExpect(jsonPath("$.problem.revisionId").value(draft))
            .andExpect(jsonPath("$.problem.hasDraft").value(true))
            .andExpect(jsonPath("$.problem.slug").value("proposed")).andExpect(jsonPath("$.problem.position").value(7))
            .andExpect(jsonPath("$.problem.stageId").value(otherStage.toString()))
            .andExpect(jsonPath("$.problem.sectorId").value(otherSector.toString()))
            .andExpect(jsonPath("$.parameterSignature").value("x")).andExpect(jsonPath("$.hints[0]").value("New hint"))
            .andExpect(jsonPath("$.referenceSolution").value("private draft"))
            .andExpect(content().string(containsString("6.1234567890123456789")));
        assertThat(db.queryForObject("SELECT count(*) FROM problem_revisions WHERE problem_id = ? AND status = 'DRAFT'",
            Integer.class, problem)).isOne();
        for (String filter : List.of("", "?status=DRAFT", "?status=PUBLISHED")) {
            admin(get(ADMIN + filter)).andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].status").value("PUBLISHED")).andExpect(jsonPath("$.items[0].hasDraft")
                    .value(true)).andExpect(jsonPath("$.items[0].referenceSolution").doesNotExist());
        }
        learner("").andExpect(content().string(beforeList));
        learner("/live").andExpect(content().string(beforeDetail));
        learner("/proposed").andExpect(status().isNotFound());
        assertThat(id("""
            SELECT s.problem_revision_id FROM submissions s JOIN test_results r ON r.submission_id = s.id
            JOIN test_cases t ON t.id = r.test_case_id
            WHERE s.id = ? AND s.problem_id = ? AND s.status = 'ACCEPTED' AND r.id = ? AND t.id = ?
              AND r.problem_revision_id = s.problem_revision_id AND t.problem_revision_id = s.problem_revision_id
              AND t.position = r.test_index AND r.status = 'PASSED' AND r.actual_output = '2'::jsonb
              AND t.args = '[1]'::jsonb AND t.expected = '2'::jsonb AND t.description = 'Original test'
            """, submission, problem, result, test)).isEqualTo(published);
        admin(delete(path)).andExpect(status().isNoContent());
        learner("/live").andExpect(status().isNotFound());
        for (String filter : List.of("DRAFT", "PUBLISHED")) {
            admin(get(ADMIN + "?status=" + filter)).andExpect(jsonPath("$.totalItems").value(0));
        }
        admin(get(ADMIN + "?status=ARCHIVED")).andExpect(jsonPath("$.totalItems").value(1));
    }

    private UUID id(String statement, Object... args) {
        return db.queryForObject(statement, UUID.class, args);
    }

    private ResultActions admin(MockHttpServletRequestBuilder request, String body) throws Exception {
        return admin(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions admin(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(jwt().jwt(t -> t.subject(admin).claim("email", "a@test"))));
    }

    private ResultActions learner(String suffix) throws Exception {
        return mvc.perform(get(PUBLIC + suffix).with(jwt().jwt(t -> t.subject(learner))));
    }
}
