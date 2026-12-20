package com.ttvz.kodeling.auth;

import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Arrays;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
class FirebaseConfiguration {
    static final String EMULATOR_HOST = "127.0.0.1:9099";
    private final String project;
    private final boolean emulator;

    FirebaseConfiguration(Environment environment) {
        project = environment.getProperty("FIREBASE_PROJECT_ID", "kodeling-ttvz");
        String host = environment.getProperty("FIREBASE_AUTH_EMULATOR_HOST");
        emulator = StringUtils.hasLength(host);

        String[] profiles = environment.getActiveProfiles();
        boolean local = profiles.length > 0
            && Arrays.stream(profiles).allMatch(Set.of("local", "test")::contains);

        if (emulator && !(local && "demo-kodeling".equals(project)
            && EMULATOR_HOST.equals(host))) {
            throw new IllegalStateException(
                "Firebase emulator requires an isolated local or test configuration"
            );
        }

        // Noua verificare
        if (emulator && !"127.0.0.1".equals(environment.getProperty("server.address"))) {
            throw new IllegalStateException(
                "Firebase emulator mode requires the backend to bind to 127.0.0.1"
            );
        }

        if (!emulator && (StringUtils.hasLength(System.getenv("FIREBASE_AUTH_EMULATOR_HOST"))
            || Arrays.asList(profiles).contains("local"))) {
            throw new IllegalStateException("Inconsistent Firebase emulator configuration");
        }

        if (!StringUtils.hasText(project)) {
            throw new IllegalStateException("Firebase project ID is required");
        }
    }

    @Bean
    Clock authClock() {
        return Clock.systemUTC();
    }

    @Bean
    JwtDecoder firebaseJwtDecoder(Clock clock) {
        return emulator ? FirebaseTokens.emulator(project, clock)
            : FirebaseTokens.production(project, clock, FirebaseTokens.GOOGLE_JWKS);
    }

    @Bean(destroyMethod = "delete")
    @Lazy
    FirebaseApp firebaseAdminApp(Environment environment) {
        GoogleCredentials credentials;
        if (emulator) {
            if (!EMULATOR_HOST.equals(System.getenv("FIREBASE_AUTH_EMULATOR_HOST"))) {
                throw new IllegalStateException("Set the Firebase Admin SDK emulator host in the process environment");
            }
            // Emulator-only credential recognized by Firebase's local REST services.
            credentials = GoogleCredentials.create(new AccessToken("owner", null));
        } else {
            String json = environment.getRequiredProperty("FIREBASE_SERVICE_ACCOUNT_JSON");
            try {
                credentials = ServiceAccountCredentials.fromStream(
                    new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
            } catch (IOException | IllegalArgumentException ex) {
                throw new IllegalStateException("Invalid Firebase service account configuration");
            }
        }
        return FirebaseApp.initializeApp(FirebaseOptions.builder().setProjectId(project)
            .setCredentials(credentials).build(), "kodeling");
    }

    boolean isEmulator() {
        return emulator;
    }
}
