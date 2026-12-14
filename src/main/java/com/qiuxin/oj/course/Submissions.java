package com.qiuxin.oj.course;

import com.qiuxin.oj.course.Models.PendingSubmission;
import com.qiuxin.oj.course.Models.Submission;
import com.qiuxin.oj.judge.JudgeOutcome;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

final class Submissions {
    private static final String SELECT = """
            SELECT s.*, p.title FROM submission s JOIN problem p ON s.problem_id = p.id
            """;

    private final Database database;

    Submissions(Database database) {
        this.database = database;
    }

    Long create(long user, long problem, String source) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement("""
                     INSERT INTO submission (user_id, problem_id, source_code)
                     SELECT ?, id, ? FROM problem WHERE id = ? AND status = 'PUBLISHED'
                     """, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, user);
            statement.setString(2, source);
            statement.setLong(3, problem);
            if (statement.executeUpdate() == 0) {
                return null;
            }
            try (var rows = statement.getGeneratedKeys()) {
                if (!rows.next()) {
                    throw new SQLException("提交未生成编号");
                }
                return rows.getLong(1);
            }
        }
    }

    List<Submission> history(long user, int page) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement(SELECT + """
                     WHERE s.user_id = ? ORDER BY s.id DESC LIMIT 21 OFFSET ?
                     """)) {
            statement.setLong(1, user);
            statement.setInt(2, (page - 1) * 20);
            try (var rows = statement.executeQuery()) {
                List<Submission> result = new ArrayList<>();
                while (rows.next()) {
                    result.add(read(rows));
                }
                return result;
            }
        }
    }

    Submission find(long id, long user) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement(SELECT + "WHERE s.id = ? AND s.user_id = ?")) {
            statement.setLong(1, id);
            statement.setLong(2, user);
            try (var rows = statement.executeQuery()) {
                return rows.next() ? read(rows) : null;
            }
        }
    }

    PendingSubmission claim() throws SQLException {
        return database.transaction(connection -> {
            PendingSubmission submission;
            try (var select = connection.prepareStatement("""
                    SELECT id, problem_id, source_code FROM submission
                    WHERE status = 'PENDING' ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED
                    """); var rows = select.executeQuery()) {
                if (!rows.next()) {
                    return null;
                }
                submission = new PendingSubmission(rows.getLong(1), rows.getLong(2), rows.getString(3));
            }
            try (var update = connection.prepareStatement("""
                    UPDATE submission SET status = 'RUNNING' WHERE id = ? AND status = 'PENDING'
                    """)) {
                update.setLong(1, submission.id());
                if (update.executeUpdate() != 1) {
                    return null;
                }
            }
            return submission;
        });
    }

    void complete(long id, JudgeOutcome outcome) throws SQLException {
        String feedback = outcome.result().equals("CE") ? "Java 编译未通过，请检查 Main 类及其语法。" : null;
        try (var connection = database.open();
             var statement = connection.prepareStatement("""
                     UPDATE submission SET status = 'FINISHED', judge_result = ?,
                            failed_case_index = ?, time_used_ms = ?, feedback = ?
                     WHERE id = ? AND status = 'RUNNING'
                     """)) {
            statement.setString(1, outcome.result());
            statement.setObject(2, outcome.failedCaseIndex());
            statement.setObject(3, outcome.timeUsedMs());
            statement.setString(4, feedback);
            statement.setLong(5, id);
            statement.executeUpdate();
        }
    }

    void fail(long id) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement("""
                     UPDATE submission SET status = 'FAILED', judge_result = 'SE',
                            feedback = '判题环境暂时不可用，请联系维护人员并稍后重新提交。'
                     WHERE id = ? AND status = 'RUNNING'
                     """)) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }

    void requeueInterrupted() throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement("""
                     UPDATE submission SET status = 'PENDING' WHERE status = 'RUNNING'
                     """)) {
            statement.executeUpdate();
        }
    }

    private static Submission read(ResultSet row) throws SQLException {
        return new Submission(row.getLong("id"), row.getLong("problem_id"), row.getString("title"),
                row.getString("source_code"), row.getString("status"), row.getString("judge_result"),
                row.getObject("failed_case_index", Integer.class), row.getObject("time_used_ms", Long.class),
                row.getString("feedback"), row.getObject("create_time", LocalDateTime.class));
    }
}
