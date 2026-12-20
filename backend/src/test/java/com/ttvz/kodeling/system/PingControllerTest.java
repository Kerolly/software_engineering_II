package com.ttvz.kodeling.system;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.ttvz.kodeling.config.ApiNoStoreCacheFilter;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

@ActiveProfiles("test")
@SpringBootTest(properties = {
    "FIREBASE_PROJECT_ID=demo-kodeling",
    "FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099"
})
@Transactional
class PingControllerTest {

    private final MockMvc mockMvc;
    private final String authSubject = UUID.randomUUID().toString();

    @Autowired
    PingControllerTest(
        WebApplicationContext context,
        ApiNoStoreCacheFilter apiNoStoreCacheFilter
    ) {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .addFilters(apiNoStoreCacheFilter)
            .apply(springSecurity())
            .build();
    }

    @Test
    void pingReturns200WithNoStoreCacheControl() throws Exception {
        mockMvc.perform(get("/api/v1/ping"))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(jsonPath("$.status").value("ok"))
            .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void postPingReturnsMethodNotAllowedProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/ping")
                .header(HttpHeaders.AUTHORIZATION, testBearer()))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    void unknownApiRouteReturnsSanitized404ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/nope")
                .header(HttpHeaders.AUTHORIZATION, testBearer()))
            .andExpect(status().isNotFound())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/not-found"))
            .andExpect(jsonPath("$.detail").value("Resource not found"));
    }

    @Test
    void pingAppearsInOpenApiDocsAtRoot() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['/api/v1/ping'].get.operationId").value("getPing"))
            .andExpect(jsonPath("$.paths['/api/v1/ping'].get.tags[0]").value("system"));
    }

    private String testBearer() {
        Instant now = Instant.now();

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
            .subject(authSubject)
            .audience("demo-kodeling")
            .issuer("https://securetoken.google.com/demo-kodeling")
            .issueTime(Date.from(now.minusSeconds(30)))
            .expirationTime(Date.from(now.plusSeconds(300)))
            .claim("auth_time", now.minusSeconds(60).getEpochSecond())
            .claim("email", "test@example.com")
            .claim("name", "Test User")
            .claim("admin", true)
            .build();

        return "Bearer " + new PlainJWT(claims).serialize();
    }

    @Test
    void protectedPathsRequireBearerAuthentication() throws Exception {
        for (String path : new String[] {
            "/api/v1/nope", "/actuator/health", "/healthz/readiness"
        }) {
            mockMvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://kodeling/errors/unauthorized"))
                .andExpect(jsonPath("$.status").value(401));
        }

        mockMvc.perform(post("/api/v1/ping"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/nope")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(
                HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""))
            .andExpect(jsonPath("$.detail").value("Valid authentication is required"));

        mockMvc.perform(get("/actuator/health")
                .header(HttpHeaders.AUTHORIZATION, testBearer()))
            .andExpect(status().isNotFound());
    }

    @Test
    void adminRouteDeniesAuthenticatedUsersIncludingAnAdminClaim() throws Exception {
        mockMvc.perform(get("/api/v1/admin/example")
                .header(HttpHeaders.AUTHORIZATION, testBearer()))
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/forbidden"))
            .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void servesDocumentationWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/v3/api-docs/swagger-config"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/swagger-ui.html"))
            .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/swagger-ui/index.html"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/swagger-ui/swagger-ui.css"))
            .andExpect(status().isOk());
    }

    @Test
    void actuatorHealthRemainsAtRoot() throws Exception {
        mockMvc.perform(get("/healthz"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
    }
}
