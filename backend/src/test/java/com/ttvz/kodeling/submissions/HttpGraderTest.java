package com.ttvz.kodeling.submissions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import com.ttvz.kodeling.grader.GraderTransport;
import com.ttvz.kodeling.problems.dto.ProblemResponse.TestCase;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.ObjectMapper;

class HttpGraderTest {
    private final UUID id = UUID.randomUUID();
    private final List<TestCase> tests = List.of(new TestCase(1, List.of(), null, null));
    private final Queue<Answer> answers = new ArrayDeque<>();
    private final List<String> requests = new ArrayList<>();
    private final List<String> authorizations = new ArrayList<>();
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/grade", exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            var answer = answers.remove();
            try {
                Thread.sleep(answer.delayMs());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            byte[] body = answer.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Retry-After", "0");
            exchange.sendResponseHeaders(answer.status(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 502, 503})
    void sendsTheContractAndRetriesOnceWhenNotAccepted(int status) {
        answers.add(new Answer(status, "", 0));
        answers.add(new Answer(200, verdict(id, 1), 0));

        var verdict = grader(5000).grade(id, "code", tests);

        assertThat(verdict.tests()).hasSize(1);
        assertThat(requests).hasSize(2);
        assertThat(requests.getFirst()).contains("\"entryPoint\":\"solve\"", "\"language\":\"PYTHON\"",
            "\"index\":1", "\"expected\":null", "\"requestId\":\"" + id + "\"");
        assertThat(authorizations).containsOnly("Bearer secret");
    }

    @Test
    void givesUpAfterTheSecondRefusal() {
        answers.add(new Answer(502, "", 0));
        answers.add(new Answer(503, "", 0));

        assertThatThrownBy(() -> grader(5000).grade(id, "code", tests)).isInstanceOf(Grader.GraderException.class);
        assertThat(requests).hasSize(2);
    }

    @Test
    void neverRetriesAfterAClientErrorOrATimeout() {
        answers.add(new Answer(401, "", 0));
        assertThatThrownBy(() -> grader(5000).grade(id, "code", tests)).hasMessageContaining("401");
        answers.add(new Answer(200, verdict(id, 1), 1000));
        assertThatThrownBy(() -> grader(200).grade(id, "code", tests)).hasMessageContaining("in time");

        assertThat(requests).hasSize(2);
    }

    @Test
    void neverRepostsWhenTheAcceptedResponseEndsEarly() {
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        server.removeContext("/grade");
        server.createContext("/grade", exchange -> {
            try (exchange) {
                calls.incrementAndGet();
                exchange.getRequestBody().readAllBytes();
                exchange.sendResponseHeaders(200, 100);
                exchange.getResponseBody().write('{');
                exchange.getResponseBody().flush();
            }
        });
        assertThatThrownBy(() -> grader(5000).grade(id, "code", tests)).hasMessageContaining("connection failed");
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void theTimeoutAlsoCoversABodyThatStalls() {
        server.removeContext("/grade");
        server.createContext("/grade", exchange -> {
            exchange.sendResponseHeaders(200, 100);
            exchange.getResponseBody().write('{');
            exchange.getResponseBody().flush();
            try {
                Thread.sleep(2000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });

        assertThatThrownBy(() -> grader(300).grade(id, "code", tests)).hasMessageContaining("in time");
    }

    @Test
    void rejectsAnAnswerThatDoesNotMatchTheRequest() {
        for (String body : new String[]{"nonsense", "{}", verdict(UUID.randomUUID(), 1), verdict(id, 2)}) {
            answers.add(new Answer(200, body, 0));
            assertThatThrownBy(() -> grader(5000).grade(id, "code", tests))
                .isInstanceOf(Grader.GraderException.class);
        }
    }

    private HttpGrader grader(int timeoutMs) {
        var transport = new GraderTransport("http://127.0.0.1:" + server.getAddress().getPort(), "secret");
        return new HttpGrader(new ObjectMapper(), transport, Duration.ofMillis(timeoutMs));
    }

    private static String verdict(UUID requestId, int index) {
        return """
            {"requestId":"%s","outcome":"COMPLETED","compileError":null,"runtime":{},"tests":[
              {"index":%d,"status":"PASSED","actualOutput":null,"stdout":"","error":null,"runtimeMs":1}]}
            """.formatted(requestId, index);
    }

    private record Answer(int status, String body, int delayMs) {
    }
}
