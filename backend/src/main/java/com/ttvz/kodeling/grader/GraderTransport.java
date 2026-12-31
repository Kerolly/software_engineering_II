package com.ttvz.kodeling.grader;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class GraderTransport {
    private static final Set<Integer> RETRYABLE = Set.of(429, 500, 502, 503);
    private static final Duration TOTAL_TIMEOUT = Duration.ofSeconds(180);
    private static final int RESPONSE_LIMIT = 1024 * 1024;
    private final URI endpoint;
    private final String secret;

    public GraderTransport(@Value("${grader.url}") String url, @Value("${grader.secret}") String secret) {
        this.endpoint = URI.create(url.replaceAll("/+$", "") + "/grade");
        this.secret = secret;
    }

    public enum Caller {
        SUBMISSION(30), EDITOR(5);

        private final HttpClient client;

        Caller(int connectSeconds) {
            client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(connectSeconds)).build();
        }
    }

    public static final class Failure extends RuntimeException {
        private final int status;

        Failure(int status, String message) {
            super(message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }

    public byte[] post(byte[] body, Caller caller, Duration timeout) {
        if (secret.isBlank()) {
            throw new Failure(503, "The grader is unavailable");
        }
        if (body.length > 256 * 1024) {
            throw new Failure(413, "The grade request exceeds 256 KiB");
        }
        var request = HttpRequest.newBuilder(endpoint).header("Authorization", "Bearer " + secret)
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
        long deadline = System.nanoTime() + TOTAL_TIMEOUT.toNanos();
        for (int attempt = 0; attempt < 2; attempt++) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                break;
            }
            var responseStatus = new AtomicInteger();
            var exchange = caller.client.sendAsync(request, info -> {
                responseStatus.set(info.statusCode());
                return HttpResponse.BodySubscribers.limiting(
                    HttpResponse.BodySubscribers.ofByteArray(), RESPONSE_LIMIT);
            });
            long delay = 10;
            try {
                var response = exchange.get(Math.min(timeout.toNanos(), remaining), TimeUnit.NANOSECONDS);
                int status = response.statusCode();
                if (status == 200) {
                    return response.body();
                }
                if (attempt == 1 || !RETRYABLE.contains(status)) {
                    throw rejection(status);
                }
                delay = response.headers().firstValue("Retry-After").filter(s -> s.matches("\\d+"))
                    .map(s -> s.replaceFirst("^0+(?!$)", ""))
                    .map(s -> s.length() > 2 ? 30L : Math.min(30L, Long.parseLong(s))).orElse(10L);
            } catch (TimeoutException ex) {
                exchange.cancel(true);
                throw new Failure(504, "The grader did not answer in time");
            } catch (ExecutionException ex) {
                int status = responseStatus.get();
                if (status != 0 && status != 200 && !RETRYABLE.contains(status)) {
                    throw rejection(status);
                }
                if (status == 200 || attempt == 1) {
                    throw new Failure(503, "The grader connection failed");
                }
            } catch (InterruptedException ex) {
                exchange.cancel(true);
                Thread.currentThread().interrupt();
                throw new Failure(503, "Interrupted while grading");
            }
            if (TimeUnit.SECONDS.toNanos(delay) >= deadline - System.nanoTime()) {
                break;
            }
            try {
                TimeUnit.SECONDS.sleep(delay);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new Failure(503, "Interrupted while grading");
            }
        }
        throw new Failure(503, "The grader is unavailable");
    }

    private static Failure rejection(int status) {
        int mappedStatus = status == 400 || status == 413 ? status : 503;
        return new Failure(mappedStatus, "The grader answered " + status);
    }
}
