package com.ttvz.kodeling.curriculum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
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
class AdminCurriculumControllerTest {
    private static final String ADMIN = "/api/v1/admin";
    private static final String LANGUAGES = ADMIN + "/languages";
    private static final String STAGES = ADMIN + "/stages";
    private static final String SECTORS = ADMIN + "/sectors";
    private final String subject = UUID.randomUUID().toString();
    private final JdbcTemplate db;
    private final MockMvc mvc;

    @Autowired
    AdminCurriculumControllerTest(JdbcTemplate db, WebApplicationContext context) {
        this.db = db;
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @BeforeEach
    void createAdmin() {
        db.update("INSERT INTO users (auth_subject, email, display_name, role) VALUES (?, 'a@test', 'Admin', 'ADMIN')",
            subject);
    }

    @Test
    void enforcesLanguageCodeLengthAtCreation() throws Exception {
        String code = "X".repeat(32);
        String body = "{\"code\":\"%s\",\"name\":\"Test\"}";
        create(LANGUAGES, body.formatted(code), LANGUAGES);
        rejected(post(LANGUAGES), body.formatted(code + "X"), 400);
    }

    @Test
    void createsEditsAndArchivesAllLevels() throws Exception {
        UUID language = create(LANGUAGES, "{\"code\":\"NEW\",\"name\":\"New language\"}", LANGUAGES)
            .id();
        assertThat(db.queryForObject("SELECT enabled FROM languages WHERE id = ?", Boolean.class, language)).isFalse();
        send(patch(LANGUAGES + "/" + language), "{\"enabled\":true}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("New language"))
            .andExpect(jsonPath("$.code").value("NEW")).andExpect(jsonPath("$.enabled").value(true));
        send(patch(LANGUAGES + "/" + language), "{\"name\":\"Renamed\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));

        Created stage = create(LANGUAGES + "/" + language + "/stages", "{\"name\":\"Foundation\"}", STAGES);
        assertThat(stage.<String>field("status")).isEqualTo("DRAFT");
        assertThat(stage.<String>field("languageId")).isEqualTo(language.toString());
        String stageUrl = STAGES + "/" + stage.id();
        send(patch(stageUrl), "{\"status\":\"LIVE\"}").andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Foundation")).andExpect(jsonPath("$.status").value("LIVE"));
        send(patch(stageUrl), "{\"name\":\"Next\",\"status\":\"DRAFT\"}").andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Next")).andExpect(jsonPath("$.status").value("DRAFT"));
        Created sector = create(stageUrl + "/sectors", "{\"name\":\"Basics\"}", SECTORS);
        assertThat(sector.<String>field("stageId")).isEqualTo(stage.id().toString());
        String sectorUrl = SECTORS + "/" + sector.id();
        send(patch(sectorUrl), "{\"name\":\"Loops\"}").andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Loops"));

        for (String url : List.of(sectorUrl, stageUrl, LANGUAGES + "/" + language)) {
            send(delete(url), "").andExpect(status().isNoContent());
            send(delete(url), "").andExpect(status().isNoContent());
            rejected(patch(url), "{\"name\":\"Rejected\"}", 409);
        }
    }

    @Test
    void reordersOnlyActiveSiblingsAndAppendsAfterArchivedPositions() throws Exception {
        UUID python = db.queryForObject("SELECT id FROM languages WHERE code = 'PYTHON'", UUID.class);
        UUID archive = create(LANGUAGES, "{\"code\":\"OLD\",\"name\":\"Old\"}", LANGUAGES).id();
        send(delete(LANGUAGES + "/" + archive), "").andExpect(status().isNoContent());
        UUID other = create(LANGUAGES, "{\"code\":\"NEW\",\"name\":\"Disabled\"}", LANGUAGES).id();
        send(put(LANGUAGES + "/order"), order(other, python)).andExpect(status().isNoContent());
        assertThat(ids("SELECT id FROM languages ORDER BY position")).containsExactly(other, archive, python);

        String siblings = LANGUAGES + "/" + python + "/stages";
        UUID first = create(siblings, "{\"name\":\"A\"}", STAGES).id();
        UUID archived = create(siblings, "{\"name\":\"B\"}", STAGES).id();
        send(delete(STAGES + "/" + archived), "").andExpect(status().isNoContent());
        UUID last = create(siblings, "{\"name\":\"C\"}", STAGES).id();
        UUID neighbor = create(LANGUAGES + "/" + other + "/stages", "{\"name\":\"Neighbor\"}", STAGES).id();
        send(put(siblings + "/order"), order(last, first)).andExpect(status().isNoContent());
        rejected(put(siblings + "/order"), order(first, neighbor), 409);
        rejected(put(siblings + "/order"), order(first, first), 400);
        rejected(put(siblings + "/order"), order(first), 409);
        assertThat(ids("SELECT id FROM stages WHERE language_id = ? ORDER BY position", python))
            .containsExactly(last, archived, first);
        assertThat(db.queryForObject("SELECT position FROM stages WHERE id = ?", Integer.class, neighbor)).isOne();

        String sectors = STAGES + "/" + first + "/sectors";
        send(put(sectors + "/order"), order()).andExpect(status().isNoContent());
        UUID a = create(sectors, "{\"name\":\"A\"}", SECTORS).id();
        UUID b = create(sectors, "{\"name\":\"B\"}", SECTORS).id();
        send(put(sectors + "/order"), order(b, a)).andExpect(status().isNoContent());
        assertThat(ids("SELECT id FROM sectors WHERE stage_id = ? ORDER BY position", first)).containsExactly(b, a);
    }

    @Test
    void rejectsMalformedBodiesAndInvalidResourcesWithoutChangingData() throws Exception {
        UUID python = db.queryForObject("SELECT id FROM languages WHERE code = 'PYTHON'", UUID.class);
        String url = LANGUAGES + "/" + python;
        for (String body : List.of("{}", "null", "{", "{\"name\":null}", "{\"enabled\":\"true\"}",
            "{\"name\":\"  \"}", "{\"code\":\"JS\",\"name\":\"Oops\"}", "{\"name\":123}")) {
            rejected(patch(url), body, 400);
        }
        rejected(post(LANGUAGES), "{\"name\":\"No code\"}", 400);
        rejected(post(LANGUAGES), "{\"code\":\"PYTHON\",\"name\":\"Duplicate\"}", 409);
        rejected(post(LANGUAGES + "/" + UUID.randomUUID() + "/stages"), "{\"name\":\"A\"}", 404);
        rejected(delete(SECTORS + "/" + UUID.randomUUID()), "", 404);
        UUID stage = create(url + "/stages", "{\"name\":\"Stage\"}", STAGES).id();
        String stageUrl = STAGES + "/" + stage;
        UUID sector = create(stageUrl + "/sectors", "{\"name\":\"Sector\"}", SECTORS).id();
        rejected(patch(stageUrl), "{\"status\":\"ARCHIVED\"}", 400);
        String sectorUrl = SECTORS + "/" + sector;
        send(delete(url), "").andExpect(status().isNoContent());
        rejected(post(url + "/stages"), "{\"name\":\"A\"}", 409);
        rejected(put(url + "/stages/order"), order(stage), 409);
        rejected(patch(stageUrl), "{\"name\":\"B\"}", 409);
        rejected(delete(stageUrl), "", 409);
        rejected(post(stageUrl + "/sectors"), "{\"name\":\"A\"}", 409);
        rejected(put(stageUrl + "/sectors/order"), order(sector), 409);
        rejected(patch(sectorUrl), "{\"name\":\"B\"}", 409);
        rejected(delete(sectorUrl), "", 409);
        assertThat(db.queryForObject("SELECT name FROM languages WHERE id = ?", String.class, python))
            .isEqualTo("Python");
        assertThat(ids("SELECT id FROM stages WHERE language_id = ? AND status = 'DRAFT'", python))
            .containsExactly(stage);
        assertThat(ids("SELECT id FROM sectors WHERE stage_id = ? AND archived_at IS NULL", stage))
            .containsExactly(sector);
    }

    @Test
    void refusesAnonymousAndOrdinaryUsersBeforeAnyCurriculumWrite() throws Exception {
        String learner = UUID.randomUUID().toString();
        db.update("INSERT INTO users (auth_subject, email, display_name) VALUES (?, 'u@test', 'User')", learner);
        UUID python = db.queryForObject("SELECT id FROM languages WHERE code = 'PYTHON'", UUID.class);
        UUID stage = create(LANGUAGES + "/" + python + "/stages", "{\"name\":\"Stage\"}", STAGES).id();
        UUID sector = create(STAGES + "/" + stage + "/sectors", "{\"name\":\"Sector\"}", SECTORS).id();
        for (var request : List.of(post(LANGUAGES), patch(LANGUAGES + "/" + python), put(LANGUAGES + "/order"),
            delete(LANGUAGES + "/" + python), post(LANGUAGES + "/" + python + "/stages"), patch(STAGES + "/" + stage),
            put(LANGUAGES + "/" + python + "/stages/order"), delete(STAGES + "/" + stage),
            post(STAGES + "/" + stage + "/sectors"), patch(SECTORS + "/" + sector),
            put(STAGES + "/" + stage + "/sectors/order"), delete(SECTORS + "/" + sector))) {
            request.contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Denied\"}");
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.with(jwt().jwt(t -> t.subject(learner)))).andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        }
        assertThat(ids("SELECT id FROM languages WHERE archived_at IS NULL")).containsExactly(python);
        assertThat(ids("SELECT id FROM stages WHERE status = 'DRAFT' AND name = 'Stage'")).containsExactly(stage);
        assertThat(ids("SELECT id FROM sectors WHERE archived_at IS NULL AND name = 'Sector'")).containsExactly(sector);
    }

    private record Created(UUID id, String json) {
        <T> T field(String key) {
            return JsonPath.read(json, "$." + key);
        }
    }

    private Created create(String url, String body, String canonical) throws Exception {
        var response = send(post(url), body).andExpect(status().isCreated()).andReturn().getResponse();
        String json = response.getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(json, "$.id"));
        assertThat(id.version()).isEqualTo(7);
        assertThat(response.getHeader("Location")).isEqualTo(canonical + "/" + id);
        return new Created(id, json);
    }

    private List<UUID> ids(String query, Object... args) {
        return db.queryForList(query, UUID.class, args);
    }

    private String order(UUID... ids) {
        String values = Arrays.stream(ids).map(id -> "\"" + id + "\"").collect(Collectors.joining(","));
        return "{\"orderedIds\":[" + values + "]}";
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.with(jwt().jwt(token -> token.subject(subject).claim("email", "a@test")))
            .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void rejected(MockHttpServletRequestBuilder request, String body, int expected) throws Exception {
        send(request, body).andExpect(status().is(expected))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(expected));
    }
}
