package com.ttvz.kodeling.auth;

import com.ttvz.kodeling.users.UserSyncService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.firewall.HttpFirewall;
import org.springframework.security.web.firewall.StrictHttpFirewall;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

    @Bean
    SecurityFilterChain apiSecurity(
        HttpSecurity http,
        ObjectMapper mapper,
        UserSyncService userSyncService,
        @Value("${springdoc.api-docs.enabled}") boolean apiDocs
    ) throws Exception {

        AuthenticationEntryPoint unauthorized = (request, response, ex) -> {
            String challenge = ex instanceof OAuth2AuthenticationException
                ? "Bearer error=\"invalid_token\"" : "Bearer";

            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, challenge);

            writeProblem(
                response, mapper, HttpStatus.UNAUTHORIZED,
                "unauthorized", "Valid authentication is required"
            );
        };

        AccessDeniedHandler forbidden = (request, response, ex) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");

            writeProblem(
                response, mapper, HttpStatus.FORBIDDEN,
                "forbidden", "Access denied"
            );
        };

        JwtAuthenticationConverter converter =
            new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(jwt -> List.of());

        var paths = PathPatternRequestMatcher.withDefaults();

        List<RequestMatcher> open = new ArrayList<>(List.of(
            paths.matcher(HttpMethod.GET, "/api/v1/ping"),
            paths.matcher(HttpMethod.GET, "/healthz")
        ));

        if (apiDocs) {
            for (String path : List.of("/v3/api-docs", "/v3/api-docs.yaml",
                "/v3/api-docs/swagger-config", "/swagger-ui.html", "/swagger-ui/**")) {
                open.add(paths.matcher(HttpMethod.GET, path));
            }
        }

        RequestMatcher publicEndpoints = new OrRequestMatcher(open);

        UserAuthorizationFilter userAuthorizationFilter =
            new UserAuthorizationFilter(
                userSyncService, mapper, publicEndpoints
            );

        return http
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(AbstractHttpConfigurer::disable)
            .requestCache(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(routes -> routes
                .requestMatchers(publicEndpoints).permitAll()
                .requestMatchers("/api/v1/admin", "/api/v1/admin/**")
                .hasRole("ADMIN")
                .anyRequest().hasAnyRole("USER", "ADMIN"))
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint(unauthorized)
                .accessDeniedHandler(forbidden))
            .oauth2ResourceServer(resource -> resource
                .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
                .authenticationEntryPoint(unauthorized)
                .accessDeniedHandler(forbidden))
            .addFilterAfter(
                userAuthorizationFilter,
                BearerTokenAuthenticationFilter.class
            )
            .build();
    }

    /** PostgreSQL cannot store or compare a NUL character. GlobalExceptionHandler answers 400. */
    @Bean
    HttpFirewall httpFirewall() {
        StrictHttpFirewall firewall = new StrictHttpFirewall();
        firewall.setAllowedParameterValues(value -> value.indexOf('\0') < 0);
        return firewall;
    }

    static void writeProblem(
        HttpServletResponse response,
        ObjectMapper mapper,
        HttpStatus status,
        String type,
        String detail
    ) throws IOException {

        ProblemDetail problem =
            ProblemDetail.forStatusAndDetail(status, detail);

        problem.setType(URI.create("https://kodeling/errors/" + type));

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        mapper.writeValue(response.getOutputStream(), problem);
    }
}
