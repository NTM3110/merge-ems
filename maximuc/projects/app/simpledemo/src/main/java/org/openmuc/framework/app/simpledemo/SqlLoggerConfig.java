package org.openmuc.framework.app.simpledemo;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

final class SqlLoggerConfig {
    private static final String CONFIG_PATH = "conf/properties/org.openmuc.framework.datalogger.sql.SqlLoggerService.cfg";
    private static final String REPO_CONFIG_PATH = "framework/" + CONFIG_PATH;

    private SqlLoggerConfig() {
    }

    static Connection getConnection() throws SQLException {
        loadPostgresDriver();
        Properties properties = loadProperties();
        return DriverManager.getConnection(required(properties, "url"), required(properties, "user"),
                required(properties, "password"));
    }

    private static void loadPostgresDriver() throws SQLException {
        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("PostgreSQL JDBC driver is not available to the simpledemo bundle", e);
        }
    }

    private static Properties loadProperties() throws SQLException {
        Path path = resolveConfigPath();
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            properties.load(input);
            return properties;
        } catch (IOException e) {
            throw new SQLException("Could not read SQL logger config: " + path.toAbsolutePath(), e);
        }
    }

    private static Path resolveConfigPath() throws SQLException {
        Path runtimePath = Path.of(CONFIG_PATH);
        if (Files.isRegularFile(runtimePath)) {
            return runtimePath;
        }
        Path repoPath = Path.of(REPO_CONFIG_PATH);
        if (Files.isRegularFile(repoPath)) {
            return repoPath;
        }
        throw new SQLException("SQL logger config not found. Expected " + runtimePath.toAbsolutePath()
                + " or " + repoPath.toAbsolutePath());
    }

    private static String required(Properties properties, String key) throws SQLException {
        String value = properties.getProperty(key);
        if (value == null || value.trim().isEmpty()) {
            throw new SQLException("Missing SQL logger config key: " + key);
        }
        return value.trim();
    }
}
