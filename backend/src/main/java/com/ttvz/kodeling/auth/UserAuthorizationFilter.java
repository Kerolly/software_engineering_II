package com.ttvz.kodeling.auth;

import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.users.User;
import com.ttvz.kodeling.users.UserRole;
import com.ttvz.kodeling.users.UserStatus;
import com.ttvz.kodeling.users.UserSyncService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;

public class UserAuthorizationFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(UserAuthorizationFilter.class);

    private static final RequestMatcher PASSWORD_ENDPOINT =
        PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/api/v1/me/password");

    private final UserSyncService userSyncService;
    private final ObjectMapper mapper;
    private final RequestMatcher publicEndpoints;

    public UserAuthorizationFilter(
        UserSyncService userSyncService,
        ObjectMapper mapper,
        RequestMatcher publicEndpoints
    ) {
        this.userSyncService = userSyncService;
        this.mapper = mapper;
        this.publicEndpoints = publicEndpoints;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return publicEndpoints.matches(request);
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        Authentication authentication =
            SecurityContextHolder.getContext().getAuthentication();

        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
            filterChain.doFilter(request, response);
            return;
        }

        Jwt jwt = jwtAuthentication.getToken();
        String email = getStringClaim(jwt, "email");

        User user;

        try {
            user = userSyncService.sync(
                jwt.getSubject(),
                email,
                getStringClaim(jwt, "name"),
                Boolean.TRUE.equals(jwt.getClaims().get("email_verified"))
            );
        } catch (BadRequestException ex) {
            SecurityConfiguration.writeProblem(
                response, mapper, HttpStatus.BAD_REQUEST,
                "bad-request", "A valid email and display name are required"
            );
            return;
        } catch (DataAccessException ex) {
            // Without this, the exception leaves the filter chain and the client gets a 403.
            LOG.error("Could not load the user of a request", ex);
            SecurityConfiguration.writeProblem(
                response, mapper, HttpStatus.INTERNAL_SERVER_ERROR,
                "internal", "An unexpected error occurred"
            );
            return;
        }

        if (user.getStatus() == UserStatus.BLOCKED) {
            SecurityConfiguration.writeProblem(
                response, mapper, HttpStatus.FORBIDDEN,
                "forbidden", "Access denied"
            );
            return;
        }

        // An administrator is one person with one address. If the address of the account changed,
        // somebody else may be using it, so the role does not follow it.
        if (user.getRole() == UserRole.ADMIN && !user.hasEmail(email)) {
            SecurityConfiguration.writeProblem(
                response, mapper, HttpStatus.FORBIDDEN,
                "forbidden", "Access denied"
            );
            return;
        }

        if (isAuthenticationTooOld(jwt, user)) {
            SecurityContextHolder.clearContext();

            response.setHeader(
                HttpHeaders.WWW_AUTHENTICATE,
                "Bearer error=\"invalid_token\""
            );

            SecurityConfiguration.writeProblem(
                response, mapper, HttpStatus.UNAUTHORIZED,
                "unauthorized", "Valid authentication is required"
            );
            return;
        }

        if (user.isMustChangePassword() && !PASSWORD_ENDPOINT.matches(request)) {
            SecurityConfiguration.writeProblem(
                response, mapper, HttpStatus.FORBIDDEN,
                "password-change-required", "Password change is required"
            );
            return;
        }

        UserPrincipal principal = UserPrincipal.from(user);

        UserAuthenticationToken localAuthentication =
            new UserAuthenticationToken(jwt, principal);

        localAuthentication.setDetails(authentication.getDetails());

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(localAuthentication);
        SecurityContextHolder.setContext(context);

        filterChain.doFilter(request, response);
    }

    private static String getStringClaim(Jwt jwt, String name) {
        Object value = jwt.getClaims().get(name);
        return value instanceof String text ? text : null;
    }

     static boolean isAuthenticationTooOld(Jwt jwt, User user) {
        Instant authNotBefore = user.getAuthNotBefore();

        if (authNotBefore == null) {
            return false;
        }

        Object authTime = jwt.getClaims().get("auth_time");

        if (!(authTime instanceof Long || authTime instanceof Integer)) {
            return true;
        }

        long earliestSecond = authNotBefore.getEpochSecond();

        if (authNotBefore.getNano() > 0) {
            earliestSecond++;
        }

        return ((Number) authTime).longValue() < earliestSecond;
    }
}
