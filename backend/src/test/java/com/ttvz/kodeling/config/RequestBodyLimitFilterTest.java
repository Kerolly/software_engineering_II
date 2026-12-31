package com.ttvz.kodeling.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ttvz.kodeling.common.exception.GlobalExceptionHandler;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

class RequestBodyLimitFilterTest {

    /** A chunked request: the server does not know the length in advance. */
    private static final Filter CHUNKED = (request, response, chain) ->
        chain.doFilter(new HttpServletRequestWrapper((HttpServletRequest) request) {
            @Override
            public long getContentLengthLong() {
                return -1;
            }
        }, response);

    private static final Filter LIMIT = new RequestBodyLimitFilter(JsonMapper.builder().build());

    @Test
    void acceptsABodyOfExactlyTheLimit() throws Exception {
        send(RequestBodyLimitFilter.MAX_BYTES, LIMIT).andExpect(status().isOk());
        send(RequestBodyLimitFilter.MAX_BYTES, CHUNKED, LIMIT).andExpect(status().isOk());
    }

    @Test
    void refusesALargerBody() throws Exception {
        expectTooLarge(send(RequestBodyLimitFilter.MAX_BYTES + 1, LIMIT));
    }

    @Test
    void refusesALargerBodyOfUnknownLength() throws Exception {
        expectTooLarge(send(RequestBodyLimitFilter.MAX_BYTES + 1, CHUNKED, LIMIT));
    }

    private static ResultActions send(int bytes, Filter... filters) throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new Echo())
            .setControllerAdvice(new GlobalExceptionHandler()).addFilters(filters).build();
        return mvc.perform(post("/echo").contentType(MediaType.APPLICATION_JSON)
            .content("{\"text\":\"" + "a".repeat(bytes - 11) + "\"}"));
    }

    private static void expectTooLarge(ResultActions result) throws Exception {
        result.andExpect(status().isContentTooLarge())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://kodeling/errors/request-too-large"));
    }

    record Body(String text) {
    }

    @RestController
    static class Echo {
        @PostMapping("/echo")
        int echo(@RequestBody Body body) {
            return body.text().length();
        }
    }
}
