package com.ttvz.kodeling.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
class OpenApiConventionTest {

    private static final Set<String> HTTP_METHODS = Set.of(
        "get", "put", "post", "delete", "options", "head", "patch", "trace");

    private static final Pattern FEATURE_TAG_PATTERN = Pattern.compile("^[a-z][a-z0-9-]*$");

    private static final Pattern VERB_NOUN_CAMEL_CASE = Pattern.compile(
        "^(get|list|create|update|patch|delete|submit|reveal|block|unblock|"
            + "publish|archive|restore|run|dryRun|ping|check|verify|reset|change|select)"
            + "[A-Z][a-zA-Z0-9]*$");

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().build();

    private final MockMvc mockMvc;

    @Autowired
    OpenApiConventionTest(WebApplicationContext context) {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void documentsBearerAuthenticationAndOperationSpecificResponses() throws Exception {
        JsonNode spec = readSpec();
        JsonNode scheme = spec.at("/components/securitySchemes/bearerAuth");
        assertThat(scheme.path("type").asString()).isEqualTo("http");
        assertThat(scheme.path("scheme").asString()).isEqualTo("bearer");
        assertThat(scheme.path("bearerFormat").asString()).isEqualTo("JWT");
        assertThat(spec.has("security")).isFalse();

        JsonNode paths = spec.path("paths");
        JsonNode ping = paths.path("/api/v1/ping").path("get");
        assertThat(ping.has("security")).isFalse();
        assertThat(ping.path("responses").has("200")).isTrue();
        assertThat(ping.path("responses").has("409")).isFalse();

        JsonNode settings = paths.path("/api/v1/admin/settings").path("get");
        assertProtectedOperation(settings, "200", "400", "401", "403");
        for (String path : List.of("/api/v1/admin/settings/{key}", "/api/v1/admin/settings/badges/{code}")) {
            var update = paths.path(path).path("patch");
            assertProtectedOperation(update, "204", "400", "401", "403", "404");
            assertThat(update.at("/responses/204").has("content")).isFalse();
        }

        JsonNode profile = paths.path("/api/v1/me");
        assertProtectedOperation(profile.path("get"), "200", "400", "401", "403");
        assertProtectedOperation(profile.path("patch"), "200", "400", "401", "403", "409");
        JsonNode password = paths.path("/api/v1/me/password").path("post");
        assertProtectedOperation(password, "204", "400", "401", "403", "409", "503");
        assertThat(password.at("/responses/204").has("content")).isFalse();
    }

    @Test
    void distinguishesAdminCurriculumResourcesFromTheLearnerCatalog() throws Exception {
        JsonNode spec = readSpec();
        JsonNode schemas = spec.at("/components/schemas");
        assertThat(schemas.at("/Stage/properties/sectors/items/$ref").asString())
            .isEqualTo("#/components/schemas/Sector");
        assertThat(schemas.at("/Sector/properties/problems/items/$ref").asString())
            .isEqualTo("#/components/schemas/Summary");
        for (String resource : List.of("Language", "Stage", "Sector")) {
            JsonNode edit = spec.path("paths").path("/api/v1/admin/" + resource.toLowerCase(java.util.Locale.ROOT)
                + "s/{id}").path("patch");
            assertProtectedOperation(edit, "200", "400", "401", "403", "404", "409");
            assertThat(edit.at("/responses/200/content/application~1json/schema/$ref").asString())
                .isEqualTo("#/components/schemas/Admin" + resource);
        }
    }

    @Test
    void documentsLeaderboardPeriodsAndSharedEntrySchema() throws Exception {
        JsonNode spec = readSpec();
        JsonNode operation = spec.path("paths").path("/api/v1/leaderboard").path("get");
        assertProtectedOperation(operation, "200", "400", "401", "403");
        assertThat(operation.path("operationId").asString()).isEqualTo("getLeaderboard");
        assertThat(operation.at("/tags/0").asString()).isEqualTo("leaderboard");
        JsonNode period = operation.at("/parameters/0");
        assertThat(period.path("name").asString()).isEqualTo("period");
        assertThat(period.path("in").asString()).isEqualTo("query");
        assertThat(period.path("required").asBoolean()).isFalse();
        assertThat(period.at("/schema/default").asString()).isEqualTo("week");
        assertThat(period.at("/schema/enum").values()).extracting(JsonNode::asString)
            .containsExactlyInAnyOrder("week", "month", "year");
        JsonNode fields = spec.at("/components/schemas/LeaderboardResponse/properties");
        assertThat(fields.at("/period/enum").values()).extracting(JsonNode::asString)
            .containsExactlyInAnyOrder("WEEK", "MONTH", "YEAR");
        assertThat(fields.at("/me/$ref").asString()).isEqualTo("#/components/schemas/LeaderboardEntry");
        assertThat(fields.at("/top/items/$ref")).isEqualTo(fields.at("/me/$ref"));
    }

    private static void assertProtectedOperation(JsonNode operation, String success, String... failures) {
        assertThat(operation.at("/security/0").has("bearerAuth")).isTrue();
        JsonNode responses = operation.path("responses");
        assertThat(responses.has(success)).isTrue();
        for (String code : failures) {
            assertThat(responses.path(code).path("content").path("application/problem+json")
                .path("schema").path("$ref").asString()).isEqualTo("#/components/schemas/ProblemDetail");
        }
    }

    private JsonNode readSpec() throws Exception {
        String rawSpec = mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        return OBJECT_MAPPER.readTree(rawSpec);
    }

    @Test
    void allOperationsFollowTagAndOperationIdConventions() throws Exception {
        JsonNode root = readSpec();
        JsonNode paths = root.path("paths");
        assertThat(paths.isObject()).isTrue();
        assertThat(paths.size()).isGreaterThan(0);

        Set<String> seenOperationIds = new HashSet<>();

        paths.properties().forEach(pathEntry -> {
            String path = pathEntry.getKey();
            JsonNode pathItem = pathEntry.getValue();

            pathItem.properties().forEach(methodEntry -> {
                String method = methodEntry.getKey();
                if (!HTTP_METHODS.contains(method)) {
                    return;
                }
                JsonNode operation = methodEntry.getValue();
                String label = method.toUpperCase() + " " + path;

                JsonNode tags = operation.path("tags");
                assertThat(tags.isArray())
                    .as("Operation %s must declare tags", label)
                    .isTrue();
                List<String> tagValues = tags.values().stream().map(JsonNode::asString).toList();
                assertThat(tagValues)
                    .as("Operation %s must have exactly one feature tag", label)
                    .hasSize(1);
                assertThat(tagValues.getFirst())
                    .as("Tag on %s must be lowercase kebab-case", label)
                    .matches(FEATURE_TAG_PATTERN);

                String operationId = operation.path("operationId").asString("");
                assertThat(operationId)
                    .as("Operation %s must have a verbNoun camelCase operationId", label)
                    .matches(VERB_NOUN_CAMEL_CASE);
                assertThat(seenOperationIds.add(operationId))
                    .as("Duplicate operationId '%s' found on %s", operationId, label)
                    .isTrue();
            });
        });
    }
}
