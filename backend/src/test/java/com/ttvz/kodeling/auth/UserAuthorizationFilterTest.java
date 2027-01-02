package com.ttvz.kodeling.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ttvz.kodeling.users.UserSyncService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

class UserAuthorizationFilterTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aDatabaseFailureIsAServerErrorAndNotAnAccessDecision() throws Exception {
        UserSyncService users = mock(UserSyncService.class);
        when(users.sync(any(), any(), any(), anyBoolean()))
            .thenThrow(new DataAccessResourceFailureException("jdbc:postgresql://db-host:5432 refused"));
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
            Jwt.withTokenValue("token").header("alg", "none").subject("someone").build()));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        new UserAuthorizationFilter(users, JsonMapper.shared(), request -> false)
            .doFilter(new MockHttpServletRequest("GET", "/api/v1/me"), response, chain);

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString())
            .contains("https://kodeling/errors/internal").doesNotContain("db-host");
        verifyNoInteractions(chain);
    }
}
