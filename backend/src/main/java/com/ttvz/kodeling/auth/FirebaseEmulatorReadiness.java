package com.ttvz.kodeling.auth;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
class FirebaseEmulatorReadiness {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(1);
    private final ObjectMapper mapper;

    FirebaseEmulatorReadiness(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    void awaitReady() {
        awaitReady(URI.create("http://" + FirebaseConfiguration.EMULATOR_HOST + "/"), 30, Duration.ofSeconds(1));
    }

    void awaitReady(URI endpoint, int attempts, Duration interval) {
        HttpRequest request = HttpRequest.newBuilder(endpoint).timeout(REQUEST_TIMEOUT).GET().build();
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(REQUEST_TIMEOUT).build()) {
            for (int attempt = 0; attempt < attempts; attempt++) {
                if (attempt > 0) {
                    Thread.sleep(interval);
                }
                if (isReady(client, request)) {
                    return;
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the Firebase Auth emulator");
        }
        throw new IllegalStateException("Firebase Auth emulator did not become ready");
    }

    private boolean isReady(HttpClient client, HttpRequest request) throws InterruptedException {
        try {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 500) {
                return false;
            }
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Unexpected Auth emulator response: HTTP " + response.statusCode());
            }
            var ready = mapper.readTree(response.body()).at("/authEmulator/ready");
            return ready.isBoolean() && ready.asBoolean();
        } catch (IOException ex) {
            return false;
        } catch (JacksonException ex) {
            throw new IllegalStateException("Invalid Firebase Auth emulator readiness response");
        }
    }
}
