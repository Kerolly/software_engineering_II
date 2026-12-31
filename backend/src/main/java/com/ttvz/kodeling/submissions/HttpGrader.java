package com.ttvz.kodeling.submissions;

import com.ttvz.kodeling.grader.GradeRequest;
import com.ttvz.kodeling.grader.GraderTransport;
import com.ttvz.kodeling.problems.dto.ProblemResponse.TestCase;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
class HttpGrader implements Grader {
    private final ObjectMapper mapper;
    private final GraderTransport transport;
    private final Duration timeout;

    @Autowired
    HttpGrader(ObjectMapper mapper, GraderTransport transport) {
        this(mapper, transport, Duration.ofSeconds(150));
    }

    HttpGrader(ObjectMapper mapper, GraderTransport transport, Duration timeout) {
        this.mapper = mapper;
        this.transport = transport;
        this.timeout = timeout;
    }

    @Override
    public Verdict grade(UUID requestId, String code, List<TestCase> tests) {
        var request = new GradeRequest(requestId, "PYTHON", "solve", code, tests.stream()
            .map(test -> new GradeRequest.GradeTest(test.position(), test.args(), test.expected())).toList());
        try {
            byte[] response = transport.post(mapper.writeValueAsBytes(request), GraderTransport.Caller.SUBMISSION,
                timeout);
            return validate(mapper.readValue(response, Verdict.class), requestId, tests);
        } catch (GraderTransport.Failure ex) {
            throw new GraderException(ex.getMessage());
        } catch (JacksonException ex) {
            throw new GraderException("The grader's answer is not valid");
        }
    }

    private static Verdict validate(Verdict verdict, UUID requestId, List<TestCase> tests) {
        boolean valid = verdict != null && requestId.toString().equals(verdict.requestId())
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
}
