package com.ziplog.batch.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 테스트 DB(ziplog_batch_test)가 없으면 만든다. TEST_DB_URL 을 직접 주면 건너뛴다
 */
public final class TestDatabase {

    public static final String NAME = "ziplog_batch_test";

    private TestDatabase() {
    }

    public static synchronized void createIfMissing() {
        if (System.getenv("TEST_DB_URL") != null) {
            return;
        }
        String url = "jdbc:postgresql://localhost:5434/ziplog";
        String user = env("DB_USERNAME", "ziplog");
        String password = env("DB_PASSWORD", "ziplog");
        try (Connection connection = DriverManager.getConnection(url, user, password);
             Statement statement = connection.createStatement()) {
            try (ResultSet rs = statement.executeQuery("SELECT 1 FROM pg_database WHERE datname = '" + NAME + "'")) {
                if (rs.next()) {
                    return;
                }
            }
            statement.execute("CREATE DATABASE " + NAME);
        } catch (SQLException e) {
            throw new IllegalStateException("테스트 DB 생성 실패 (docker compose up -d 확인)", e);
        }
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
