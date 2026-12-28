package com.ttvz.kodeling.submissions;

import com.ttvz.kodeling.problems.dto.ProblemResponse.TestCase;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** The grader service over HTTP, with the single retry of docs/design/grader.md, section 2. */
@Component
class HttpGrader implements Grader {
    private static final int MAX_RESPONSE_BYTES = 1024 * 1024;
    private static final Set<Integer> NOT_ACCEPTED = Set.of(429, 500, 502, 503);
    private static final int MAX_RETRY_AFTER_SECONDS = 30;

    private final HttpClient client = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(30)).build();
    private final ObjectMapper mapper;
    private final URI endpoint;
    private final String secret;
    private final Duration attemptTimeout;
    private final Duration totalTimeout;
    private final Duration defaultRetryDelay;

    @Autowired
    HttpGrader(ObjectMapper mapper, @Value("${grader.url}") String url, @Value("${grader.secret}") String secret) {
        this(mapper, url, secret, Duration.ofSeconds(150), Duration.ofSeconds(180), Duration.ofSeconds(10));
    }

    HttpGrader(ObjectMapper mapper, String url, String secret, Duration attemptTimeout, Duration totalTimeout,
               Duration defaultRetryDelay) {
        this.mapper = mapper;
        this.endpoint = URI.create(url.replaceAll("/+$", "") + "/grade");
        this.secret = secret;
        this.attemptTimeout = attemptTimeout;
        this.totalTimeout = totalTimeout;
        this.defaultRetryDelay = defaultRetryDelay;
    }

    @Override
    public Verdict grade(UUID requestId, String code, List<TestCase> tests) {
        // The function is always "solve" (docs/design/database.md).
        byte[] body = mapper.writeValueAsBytes(new Request(requestId.toString(), "PYTHON", "solve", code,
            tests.stream().map(test -> new Case(test.position(), test.args(), test.expected())).toList()));
        long deadline = System.nanoTime() + totalTimeout.toNanos();

        Attempt first = send(body, attemptTimeout);
        if (first.retryAfter() != null) {
            sleep(first.retryAfter());
            Duration left = Duration.ofNanos(deadline - System.nanoTime());
            if (left.isPositive()) {
                first = send(body, left.compareTo(attemptTimeout) < 0 ? left : attemptTimeout);
            }
        }
        if (first.verdict() == null) {
            throw new GraderException(first.failure());
        }
        return validate(first.verdict(), requestId, tests);
    }

    /** A non-null retryAfter means the grader did not accept the request, so sending it again is safe. */
    private Attempt send(byte[] body, Duration timeout) {
        var request = HttpRequest.newBuilder(endpoint)
            .header("Authorization", "Bearer " + secret)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofByteArray(body))
            .build();
        var answering = new AtomicBoolean();
        var exchange = client.sendAsync(request, info -> {
            answering.set(info.statusCode() == 200);
            return HttpResponse.BodySubscribers.limiting(HttpResponse.BodySubscribers.ofByteArray(),
                MAX_RESPONSE_BYTES);
        });
        try {
            // HttpRequest.timeout stops at the headers; this also covers a body that never ends.
            var response = exchange.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
            int status = response.statusCode();
            if (status != 200) {
                Duration retry = NOT_ACCEPTED.contains(status) ? retryAfter(response) : null;
                return new Attempt(null, retry, "The grader answered " + status);
            }
            return new Attempt(mapper.readValue(response.body(), Verdict.class), null, null);
        } catch (TimeoutException ex) {
            // It may still be running: never retry after our own timeout.
            exchange.cancel(true);
            throw new GraderException("The grader did not answer in time", ex);
        } catch (ExecutionException ex) {
            if (answering.get()) {
                throw new GraderException("The grader's answer was cut off or is too large", ex);
            }
            return new Attempt(null, defaultRetryDelay,
                "Could not reach the grader: " + ex.getCause().getClass().getName());
        } catch (JacksonException ex) {
            // Not chained: the parser's message can quote the output of user code.
            throw new GraderException("The grader's answer is not valid");
        } catch (InterruptedException ex) {
            exchange.cancel(true);
            Thread.currentThread().interrupt();
            throw new GraderException("Interrupted while grading", ex);
        }
    }

    private Duration retryAfter(HttpResponse<?> response) {
        return response.headers().firstValue("Retry-After")
            .filter(value -> value.matches("\\d{1,6}"))
            .map(value -> Duration.ofSeconds(Math.min(Integer.parseInt(value), MAX_RETRY_AFTER_SECONDS)))
            .orElse(defaultRetryDelay);
    }

    private static void sleep(Duration delay) {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new GraderException("Interrupted while grading", ex);
        }
    }

    private static Verdict validate(Verdict verdict, UUID requestId, List<TestCase> tests) {
        boolean valid = requestId.toString().equals(verdict.requestId())
            && verdict.outcome() != null
            && (verdict.outcome() != Outcome.COMPILE_ERROR || verdict.compileError() != null)
            && verdict.tests() != null
            && verdict.tests().size() == tests.size()
            && verdict.tests().stream().allMatch(result -> result != null && result.status() != null)
            && verdict.tests().stream().map(Result::index).collect(Collectors.toSet())
                .equals(tests.stream().map(TestCase::position).collect(Collectors.toSet()));
        if (!valid) {
            throw new GraderException("The grader's answer does not match the request");
        }
        return verdict;
    }

    private record Attempt(Verdict verdict, Duration retryAfter, String failure) {
    }

    private record Request(String requestId, String language, String entryPoint, String code, List<Case> tests) {
    }

    private record Case(int index, List<Object> args, Object expected) {
    }
}
