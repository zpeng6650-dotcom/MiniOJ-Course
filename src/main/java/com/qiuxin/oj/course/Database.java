package com.qiuxin.oj.course;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

final class Database {
    private final String url;
    private final Properties properties = new Properties();

    Database(String url, String username, String password) {
        this.url = url;
        properties.setProperty("user", username);
        properties.setProperty("password", password);
    }

    Connection open() throws SQLException {
        return DriverManager.getConnection(url, properties);
    }

    <T> T transaction(Transaction<T> action) throws SQLException {
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try {
                T result = action.execute(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    @FunctionalInterface
    interface Transaction<T> {
        T execute(Connection connection) throws SQLException;
    }
}
