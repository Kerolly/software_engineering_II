package com.ttvz.kodeling.system;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ttvz.kodeling.config.ApiNoStoreCacheFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class PingControllerTest {

    private final MockMvc mockMvc;

    @Autowired
    PingControllerTest(WebApplicationContext context, ApiNoStoreCacheFilter apiNoStoreCacheFilter) {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .addFilters(apiNoStoreCacheFilter)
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
        mockMvc.perform(post("/api/v1/ping"))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    void unknownApiRouteReturnsSanitized404ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/nope"))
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

    @Test
    void actuatorHealthRemainsAtRoot() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
    }
}
