package com.example.treecalc.util;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;

public class DbUtil {
    private static final Object LOCK = new Object();
    private static HikariDataSource dataSource;

    public Connection getConnection() {
        try {
            return dataSource().getConnection();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to get database connection", e);
        }
    }

    public static void shutdown() {
        synchronized (LOCK) {
            if (dataSource != null) {
                dataSource.close();
                dataSource = null;
            }
        }
    }

    private HikariDataSource dataSource() {
        HikariDataSource current = dataSource;
        if (current != null && !current.isClosed()) {
            return current;
        }
        synchronized (LOCK) {
            if (dataSource == null || dataSource.isClosed()) {
                dataSource = createDataSource();
            }
            return dataSource;
        }
    }

    private HikariDataSource createDataSource() {
        String url = config("DB_URL", "db.url");
        String user = config("DB_USER", "db.user");
        String password = config("DB_PASSWORD", "db.password");
        if (isBlank(url) || isBlank(user)) {
            throw new AppException(
                    ErrorCode.INVALID_ARGUMENT,
                    "database config is required: DB_URL/DB_USER/DB_PASSWORD or db.url/db.user/db.password"
            );
        }
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(user);
        config.setPassword(password == null ? "" : password);
        config.setMaximumPoolSize(5);
        config.setMinimumIdle(1);
        config.setPoolName("treecalc-hikari-pool");
        config.setConnectionTimeout(10_000);
        config.setIdleTimeout(60_000);
        config.setMaxLifetime(600_000);
        return new HikariDataSource(config);
    }

    private String config(String envName, String propertyName) {
        String value = System.getenv(envName);
        if (!isBlank(value)) {
            return value;
        }
        return System.getProperty(propertyName);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
