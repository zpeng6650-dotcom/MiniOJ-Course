package com.qiuxin.oj.course;

import java.time.LocalDateTime;

public final class Models {
    private Models() {}

    public enum Role { STUDENT, AUTHOR, REVIEWER }
    public enum ProblemStatus { DRAFT, PENDING, REJECTED, PUBLISHED }

    public record User(long id, String username, Role role) {}

    public record Problem(long id, String title, String content, int difficulty, int timeLimitMs,
                          int memoryLimitKb, long authorId, ProblemStatus status, String reviewNote,
                          String reviewer, LocalDateTime reviewedAt) {}

    public record TestCase(int orderNo, String inputData, String expectedOutput) {}

    public record Submission(long id, long problemId, String title, String sourceCode,
                             String status, String result, Integer failedCase, Long timeMs,
                             String feedback, LocalDateTime createdAt) {}

    record PendingSubmission(long id, long problemId, String sourceCode) {}
}
