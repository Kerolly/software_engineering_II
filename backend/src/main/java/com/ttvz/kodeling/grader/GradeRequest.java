package com.ttvz.kodeling.grader;

import java.util.List;
import java.util.UUID;

public record GradeRequest(UUID requestId, String language, String entryPoint, String code, List<GradeTest> tests) {
    public record GradeTest(int index, List<Object> args, Object expected) {
    }
}
