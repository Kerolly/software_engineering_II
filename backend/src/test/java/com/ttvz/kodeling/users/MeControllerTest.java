package com.ttvz.kodeling.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@ActiveProfiles("test")
@SpringBootTest(properties = {
    "FIREBASE_PROJECT_ID=demo-kodeling",
    "FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099"
})
class MeControllerTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserStreakRepository userStreakRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final MockMvc mockMvc;

    private final String authSubject = UUID.randomUUID().toString();

    @Autowired
    MeControllerTest(WebApplicationContext context) {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    @AfterEach
    void cleanUp() {
        userRepository.findByAuthSubject(authSubject)
            .ifPresent(user -> {
                userStreakRepository.deleteById(user.getId());
                userRepository.deleteById(user.getId());
            });
    }

    @Test
    void returnsCurrentUserProfile() throws Exception {
        mockMvc.perform(get("/api/v1/me")
                .header(HttpHeaders.AUTHORIZATION, testBearer()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").isNotEmpty())
            .andExpect(jsonPath("$.email").value("test@example.com"))
            .andExpect(jsonPath("$.displayName").value("Test User"))
            .andExpect(jsonPath("$.role").value("USER"))
            .andExpect(jsonPath("$.timeZone").value("UTC"))
            .andExpect(jsonPath("$.xp").value(0))
            .andExpect(jsonPath("$.level").value(1))
            .andExpect(jsonPath("$.currentStreak").value(0))
            .andExpect(jsonPath("$.mustChangePassword").value(false))
            .andExpect(jsonPath("$.authSubject").doesNotExist())
            .andExpect(jsonPath("$.blockedReason").doesNotExist());
    }

    @Test
    void profileRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/v1/me")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"timeZone": "Europe/Bucharest"}
                    """))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void firstTimeZoneChangeDoesNotStartCooldown() throws Exception {
        updateTimeZone("Europe/Bucharest")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.timeZone").value("Europe/Bucharest"));

        assertThat(currentUser().getTimeZone())
            .isEqualTo("Europe/Bucharest");

        assertThat(currentUser().getTimeZoneChangedAt()).isNull();
    }

    @Test
    void secondTimeZoneChangeStartsCooldown() throws Exception {
        updateTimeZone("Europe/Bucharest")
            .andExpect(status().isOk());

        updateTimeZone("Europe/Paris")
            .andExpect(status().isOk());

        assertThat(currentUser().getTimeZoneChangedAt())
            .isNotNull();
    }

    @Test
    void rejectsTimeZoneChangeDuringCooldown() throws Exception {
        updateTimeZone("Europe/Bucharest")
            .andExpect(status().isOk());

        updateTimeZone("Europe/Paris")
            .andExpect(status().isOk());

        updateTimeZone("Europe/London")
            .andExpect(status().isConflict());

        assertThat(currentUser().getTimeZone())
            .isEqualTo("Europe/Paris");
    }

    @Test
    void allowsTimeZoneChangeAfterCooldown() throws Exception {
        updateTimeZone("Europe/Bucharest")
            .andExpect(status().isOk());

        updateTimeZone("Europe/Paris")
            .andExpect(status().isOk());

        jdbcTemplate.update("""
            UPDATE users
            SET time_zone_changed_at = CURRENT_TIMESTAMP - INTERVAL '8 days'
            WHERE auth_subject = ?
            """, authSubject);

        updateTimeZone("Europe/London")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.timeZone").value("Europe/London"));

        assertThat(currentUser().getTimeZone())
            .isEqualTo("Europe/London");
    }

    @Test
    void rejectsInvalidTimeZone() throws Exception {
        updateTimeZone("Invalid/Zone")
            .andExpect(status().isBadRequest());

        updateTimeZone("")
            .andExpect(status().isBadRequest());

        updateTimeZone("   ")
            .andExpect(status().isBadRequest());

        assertThat(currentUser().getTimeZone())
            .isEqualTo("UTC");
    }

    @Test
    void sameTimeZoneDoesNotRestartCooldown() throws Exception {
        updateTimeZone("Europe/Bucharest")
            .andExpect(status().isOk());

        updateTimeZone("Europe/Paris")
            .andExpect(status().isOk());

        Instant changedAt = currentUser().getTimeZoneChangedAt();

        updateTimeZone("Europe/Paris")
            .andExpect(status().isOk());

        assertThat(currentUser().getTimeZoneChangedAt())
            .isEqualTo(changedAt);
    }

    private User currentUser() {
        return userRepository.findByAuthSubject(authSubject)
            .orElseThrow();
    }

    private ResultActions updateTimeZone(String timeZone) throws Exception {
        return mockMvc.perform(patch("/api/v1/me")
            .header(HttpHeaders.AUTHORIZATION, testBearer())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"timeZone": "%s"}
                """.formatted(timeZone)));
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
            .build();

        return "Bearer " + new PlainJWT(claims).serialize();
    }
}
