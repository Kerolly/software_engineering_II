package com.ttvz.kodeling.problems.admin;

import com.ttvz.kodeling.grader.GradeRequest;
import com.ttvz.kodeling.grader.GraderTransport;
import com.ttvz.kodeling.problems.admin.Grading.GradeOutcome;
import com.ttvz.kodeling.problems.admin.Grading.GradeReport;
import com.ttvz.kodeling.problems.admin.Grading.GradeTestResult;
import com.ttvz.kodeling.problems.admin.Grading.TestStatus;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
class GraderClient {
    private final GraderTransport transport;
    private final ObjectMapper json;
    private final int timeoutMs;

    GraderClient(ObjectMapper json, GraderTransport transport,
                 @Value("${kodeling.grader.timeout-ms:150000}") int timeoutMs) {
        this.json = json;
        this.transport = transport;
        if (timeoutMs < 1 || timeoutMs > 150000) {
            throw new IllegalArgumentException("Grader timeout must be between 1 and 150000 milliseconds");
        }
        this.timeoutMs = timeoutMs;
    }

    GradeReport grade(GradeRequest input) {
        for (var test : input.tests()) {
            if (!validJson(json.valueToTree(test.args()), 0) || !validJson(json.valueToTree(test.expected()), 0)) {
                throw new GradeFailure(HttpStatus.BAD_REQUEST, "grader-input",
                    "Test " + test.index() + " exceeds the grader's JSON depth or numeric range");
            }
        }
        try {
            byte[] response = transport.post(json.writeValueAsBytes(input), GraderTransport.Caller.EDITOR,
                Duration.ofMillis(timeoutMs));
            return verified(input, response);
        } catch (GraderTransport.Failure ex) {
            if (ex.status() == 400 || ex.status() == 413) {
                throw new GradeFailure(HttpStatus.BAD_REQUEST, "grader-input", "The grader rejected the input");
            }
            if (ex.status() == 504) {
                throw new GradeFailure(HttpStatus.GATEWAY_TIMEOUT, "grader-timeout", "The grader timed out");
            }
            throw GradeFailure.unavailable();
        }
    }

    // Mirror #33's plainJsonProblem over the JSON values as parsed by its JavaScript runtime.
    private static boolean validJson(JsonNode value, int depth) {
        if (depth > 32) {
            return false;
        }
        if (value.isNumber()) {
            double number = value.doubleValue();
            return Double.isFinite(number) && (number != Math.rint(number) || Math.abs(number) <= 9007199254740991L);
        }
        for (JsonNode child : value) {
            if (!validJson(child, depth + 1)) {
                return false;
            }
        }
        return true;
    }

    private GradeReport verified(GradeRequest request, byte[] bytes) {
        try {
            JsonNode root = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(bytes);
            if (root == null || !request.requestId().toString().equals(root.path("requestId").asString(""))
                || !root.path("outcome").isString() || !root.has("compileError") || !root.path("tests").isArray()
                || root.path("tests").size() != request.tests().size()) {
                throw invalid();
            }
            JsonNode runtime = root.path("runtime");
            for (String key : Set.of("deno", "python", "pyodide")) {
                if (!runtime.path(key).isString() || runtime.get(key).stringValue().isBlank()) {
                    throw invalid();
                }
            }
            validateError(root.get("compileError"));
            for (JsonNode test : root.get("tests")) {
                if (!test.path("index").isIntegralNumber() || !test.path("index").canConvertToInt()
                    || !test.path("status").isString() || !test.has("actualOutput") || !test.path("stdout").isString()
                    || !test.has("error") || !test.path("runtimeMs").isIntegralNumber()
                    || !test.get("runtimeMs").canConvertToLong() || test.get("runtimeMs").longValue() < 0) {
                    throw invalid();
                }
                validateError(test.get("error"));
            }
            GradeReport report = json.treeToValue(root, GradeReport.class);
            if (report.outcome() == null || (report.outcome() == GradeOutcome.COMPILE_ERROR)
                != (report.compileError() != null)) {
                throw invalid();
            }
            var indexed = new HashMap<Integer, GradeTestResult>();
            for (var test : report.tests()) {
                if (test.status() == null || indexed.put(test.index(), test) != null
                    || (test.status() == TestStatus.PASSED && test.error() != null)
                    || (report.outcome() == GradeOutcome.COMPILE_ERROR && test.status() != TestStatus.NOT_EXECUTED)) {
                    throw invalid();
                }
            }
            var ordered = new ArrayList<GradeTestResult>();
            for (var test : request.tests()) {
                var result = indexed.get(test.index());
                if (result == null) {
                    throw invalid();
                }
                ordered.add(result);
            }
            return new GradeReport(report.requestId(), report.outcome(), report.compileError(), ordered,
                report.runtime());
        } catch (JacksonException ex) {
            throw invalid();
        }
    }

    private static void validateError(JsonNode error) {
        if (!error.isNull() && (!error.path("type").isString() || !error.path("message").isString()
            || !error.has("line") || !(error.get("line").isNull() || (error.get("line").isIntegralNumber()
            && error.get("line").canConvertToInt() && error.get("line").intValue() > 0)))) {
            throw invalid();
        }
    }

    private static GradeFailure invalid() {
        return new GradeFailure(HttpStatus.BAD_GATEWAY, "invalid-grader-response",
            "The grader returned an incomplete or invalid report");
    }
}
