package com.ttvz.kodeling.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class FirebaseEmulatorReadinessTest {
    private final FirebaseEmulatorReadiness readiness = new FirebaseEmulatorReadiness(JsonMapper.builder().build());
    private final AtomicInteger requests = new AtomicInteger();
    private HttpServer server;
    private URI endpoint;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
        server.createContext("/", exchange -> {
            try (exchange) {
                int count = requests.incrementAndGet();
                byte[] body = ("{\"authEmulator\":{\"ready\":" + (count >= 3) + "}}").getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(count == 1 ? 503 : 200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void waitsForTheReadyFlagEvenAfterTheServerAcceptsRequests() {
        readiness.awaitReady(endpoint, 3, Duration.ZERO);
        assertThat(requests.get()).isEqualTo(3);
    }

    @Test
    void failsIfTheEmulatorIsStillStartingAfterTheLastAttempt() {
        assertThatThrownBy(() -> readiness.awaitReady(endpoint, 2, Duration.ZERO))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("did not become ready");
        assertThat(requests.get()).isEqualTo(2);
    }
}
