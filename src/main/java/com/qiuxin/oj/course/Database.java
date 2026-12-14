package com.qiuxin.oj.course;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;

final class Database implements AutoCloseable {
    private final HikariDataSource pool;

    Database(String url, String username, String password) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setPoolName("minioj-jdbc");
        config.setMinimumIdle(2);
        config.setMaximumPoolSize(12);
        config.setConnectionTimeout(2500);
        pool = new HikariDataSource(config);
    }

    Connection open() throws SQLException {
        return pool.getConnection();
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

    @Override
    public void close() {
        pool.close();
    }

    @FunctionalInterface
    interface Transaction<T> {
        T execute(Connection connection) throws SQLException;
    }
}
