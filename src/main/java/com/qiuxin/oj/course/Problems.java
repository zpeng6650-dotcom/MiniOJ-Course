package com.qiuxin.oj.course;

import com.qiuxin.oj.course.Models.Problem;
import com.qiuxin.oj.course.Models.ProblemStatus;
import com.qiuxin.oj.course.Models.TestCase;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

final class Problems {
    private static final String SELECT = """
            SELECT p.*, reviewer.username AS reviewer
            FROM problem p LEFT JOIN app_user reviewer ON p.reviewed_by = reviewer.id
            """;

    private final Database database;

    Problems(Database database) {
        this.database = database;
    }

    List<Problem> published(String query, int page) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement(SELECT + """
                     WHERE p.status = 'PUBLISHED' AND LOCATE(?, p.title) > 0
                     ORDER BY p.id DESC LIMIT 21 OFFSET ?
                     """)) {
            statement.setString(1, query);
            statement.setInt(2, (page - 1) * 20);
            return list(statement);
        }
    }

    List<Problem> forAuthor(long author) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement(SELECT + "WHERE p.created_by = ? ORDER BY p.id DESC")) {
            statement.setLong(1, author);
            return list(statement);
        }
    }

    List<Problem> forReviewer() throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement(SELECT + """
                     WHERE p.status IN ('PENDING','REJECTED','PUBLISHED')
                     ORDER BY (p.status = 'PENDING') DESC, p.id DESC
                     """)) {
            return list(statement);
        }
    }

    Problem find(long id) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement(SELECT + "WHERE p.id = ?")) {
            statement.setLong(1, id);
            try (var rows = statement.executeQuery()) {
                return rows.next() ? read(rows) : null;
            }
        }
    }

    List<TestCase> cases(long id) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement("""
                     SELECT order_no, input_data, expected_output
                     FROM test_case WHERE problem_id = ? ORDER BY order_no
                     """)) {
            statement.setLong(1, id);
            try (var rows = statement.executeQuery()) {
                List<TestCase> cases = new ArrayList<>();
                while (rows.next()) {
                    cases.add(new TestCase(rows.getInt(1), rows.getString(2), rows.getString(3)));
                }
                return cases;
            }
        }
    }

    long create(long author, ProblemInput input) throws SQLException {
        return database.transaction(connection -> insert(connection, author, input));
    }

    boolean update(long id, long author, ProblemInput input) throws SQLException {
        return database.transaction(connection -> {
            try (var statement = connection.prepareStatement("""
                    UPDATE problem SET title = ?, content = ?, difficulty = ?, time_limit_ms = ?,
                                       memory_limit_kb = ?
                    WHERE id = ? AND created_by = ? AND status IN ('DRAFT','REJECTED')
                    """)) {
                bindInput(statement, input);
                statement.setLong(6, id);
                statement.setLong(7, author);
                if (statement.executeUpdate() == 0) {
                    return false;
                }
            }
            try (var statement = connection.prepareStatement("DELETE FROM test_case WHERE problem_id = ?")) {
                statement.setLong(1, id);
                statement.executeUpdate();
            }
            insertCases(connection, id, input.cases());
            return true;
        });
    }

    boolean submitForReview(long id, long author) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement("""
                     UPDATE problem SET status = 'PENDING', review_note = NULL, reviewed_by = NULL, reviewed_at = NULL
                     WHERE id = ? AND created_by = ? AND status IN ('DRAFT','REJECTED')
                       AND EXISTS (SELECT 1 FROM test_case WHERE problem_id = ?)
                     """)) {
            statement.setLong(1, id);
            statement.setLong(2, author);
            statement.setLong(3, id);
            return statement.executeUpdate() == 1;
        }
    }

    boolean review(long id, long reviewer, boolean approved, String comment) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement("""
                     UPDATE problem SET status = ?, reviewed_by = ?, review_note = ?, reviewed_at = CURRENT_TIMESTAMP
                     WHERE id = ? AND status = 'PENDING' AND created_by <> ?
                     """)) {
            statement.setString(1, approved ? "PUBLISHED" : "REJECTED");
            statement.setLong(2, reviewer);
            statement.setString(3, comment);
            statement.setLong(4, id);
            statement.setLong(5, reviewer);
            return statement.executeUpdate() == 1;
        }
    }

    void seed(long author, long reviewer, String title, String content, List<TestCase> cases) throws SQLException {
        database.transaction(connection -> {
            try (var statement = connection.prepareStatement("SELECT id FROM problem WHERE created_by = ? AND title = ?")) {
                statement.setLong(1, author);
                statement.setString(2, title);
                try (var rows = statement.executeQuery()) {
                    if (rows.next()) {
                        return null;
                    }
                }
            }
            long id = insert(connection, author, new ProblemInput(title, content, 1, 3000, 65536, cases));
            try (var statement = connection.prepareStatement("""
                    UPDATE problem SET status = 'PUBLISHED', reviewed_by = ?, review_note = '课程演示题',
                                       reviewed_at = CURRENT_TIMESTAMP WHERE id = ?
                    """)) {
                statement.setLong(1, reviewer);
                statement.setLong(2, id);
                statement.executeUpdate();
            }
            return null;
        });
    }

    private static long insert(Connection connection, long author, ProblemInput input) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO problem (title, content, difficulty, time_limit_ms, memory_limit_kb, created_by)
                VALUES (?, ?, ?, ?, ?, ?)
                """, Statement.RETURN_GENERATED_KEYS)) {
            bindInput(statement, input);
            statement.setLong(6, author);
            statement.executeUpdate();
            try (var rows = statement.getGeneratedKeys()) {
                if (!rows.next()) {
                    throw new SQLException("题目未生成编号");
                }
                long id = rows.getLong(1);
                insertCases(connection, id, input.cases());
                return id;
            }
        }
    }

    private static void bindInput(PreparedStatement statement, ProblemInput input) throws SQLException {
        statement.setString(1, input.title());
        statement.setString(2, input.content());
        statement.setInt(3, input.difficulty());
        statement.setInt(4, input.timeMs());
        statement.setInt(5, input.memoryKb());
    }

    private static void insertCases(Connection connection, long id, List<TestCase> cases) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO test_case (problem_id, order_no, input_data, expected_output) VALUES (?, ?, ?, ?)
                """)) {
            for (TestCase test : cases) {
                statement.setLong(1, id);
                statement.setInt(2, test.orderNo());
                statement.setString(3, test.inputData());
                statement.setString(4, test.expectedOutput());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private static List<Problem> list(PreparedStatement statement) throws SQLException {
        try (var rows = statement.executeQuery()) {
            List<Problem> result = new ArrayList<>();
            while (rows.next()) {
                result.add(read(rows));
            }
            return result;
        }
    }

    private static Problem read(ResultSet row) throws SQLException {
        return new Problem(row.getLong("id"), row.getString("title"), row.getString("content"),
                row.getInt("difficulty"), row.getInt("time_limit_ms"), row.getInt("memory_limit_kb"),
                row.getLong("created_by"), ProblemStatus.valueOf(row.getString("status")),
                row.getString("review_note"), row.getString("reviewer"), row.getObject("reviewed_at", LocalDateTime.class));
    }

    record ProblemInput(String title, String content, int difficulty, int timeMs,
                        int memoryKb, List<TestCase> cases) {}
}
