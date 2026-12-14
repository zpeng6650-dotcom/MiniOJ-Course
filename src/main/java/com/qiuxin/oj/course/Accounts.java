package com.qiuxin.oj.course;

import java.sql.SQLException;

import com.qiuxin.oj.course.Models.Role;
import com.qiuxin.oj.course.Models.User;

final class Accounts {
    private final Database database;

    Accounts(Database database) {
        this.database = database;
    }

    User authenticate(String username, String password) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement(
                     "SELECT id, username, role, password_hash FROM app_user WHERE username = ?")) {
            statement.setString(1, username);
            try (var rows = statement.executeQuery()) {
                if (rows.next() && Passwords.matches(password, rows.getString("password_hash"))) {
                    return new User(rows.getLong("id"), rows.getString("username"),
                            Role.valueOf(rows.getString("role")));
                }
                return null;
            }
        }
    }

    long ensure(String username, String password, Role role) throws SQLException {
        try (var connection = database.open();
             var insert = connection.prepareStatement("""
                     INSERT INTO app_user (username, password_hash, role) VALUES (?, ?, ?)
                     ON DUPLICATE KEY UPDATE id = id
                     """);
             var select = connection.prepareStatement("SELECT id FROM app_user WHERE username = ?")) {
            insert.setString(1, username);
            insert.setString(2, Passwords.hash(password));
            insert.setString(3, role.name());
            insert.executeUpdate();
            select.setString(1, username);
            try (var rows = select.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("初始化账号未写入");
                }
                return rows.getLong(1);
            }
        }
    }
}
