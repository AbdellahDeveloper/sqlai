package com.sqlai.harness.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

import com.sqlai.core.project.database.ProjectDatabaseConnectionFactory;
import com.sqlai.core.project.database.SqliteConnectionFactory;

public class HarnessDatabaseInitializer {

    private final ProjectDatabaseConnectionFactory connectionFactory;

    public HarnessDatabaseInitializer() {
        this(new SqliteConnectionFactory());
    }

    public HarnessDatabaseInitializer(ProjectDatabaseConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "Connection factory cannot be null");
    }

    public void initializeIndex(Path indexPath) throws SQLException {
        ensureParentDirectory(indexPath);
        try (Connection connection = connectionFactory.getConnection(indexPath);
             Statement statement = connection.createStatement()) {

            statement.execute("""
                CREATE TABLE IF NOT EXISTS models (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    provider TEXT NOT NULL,
                    model_id TEXT NOT NULL,
                    api_url TEXT,
                    api_key TEXT,
                    context_window INTEGER NOT NULL DEFAULT 128000,
                    supports_tools INTEGER NOT NULL DEFAULT 1,
                    reasoning_effort TEXT NOT NULL DEFAULT 'DEFAULT',
                    is_default INTEGER NOT NULL DEFAULT 0
                );
            """);

            try (var columns = connection.getMetaData().getColumns(null, null, "models", "reasoning_effort")) {
                if (!columns.next()) {
                    statement.execute("ALTER TABLE models ADD COLUMN reasoning_effort TEXT NOT NULL DEFAULT 'DEFAULT'");
                }
            }
            statement.execute("""
                CREATE TABLE IF NOT EXISTS harnesses (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    command TEXT,
                    default_args TEXT,
                    working_directory TEXT,
                    enabled INTEGER NOT NULL DEFAULT 1
                );
            """);
        }
    }

    public void initializeProject(Path projectDbPath) throws SQLException {
        ensureParentDirectory(projectDbPath);
        try (Connection connection = connectionFactory.getConnection(projectDbPath);
             Statement statement = connection.createStatement()) {

            statement.execute("""
                CREATE TABLE IF NOT EXISTS conversations (
                    conversation_id TEXT PRIMARY KEY,
                    title TEXT NOT NULL,
                    mode TEXT NOT NULL DEFAULT 'PLAN',
                    model_id TEXT,
                    harness_id TEXT,
                    created_at TEXT NOT NULL
                );
            """);

            statement.execute("""
                CREATE TABLE IF NOT EXISTS messages (
                    id TEXT PRIMARY KEY,
                    conversation_id TEXT NOT NULL,
                    type TEXT NOT NULL,
                    content TEXT,
                    tool_call_id TEXT,
                    tool_name TEXT,
                    metadata TEXT,
                    created_at TEXT NOT NULL,
                    FOREIGN KEY (conversation_id) REFERENCES conversations(conversation_id) ON DELETE CASCADE
                );
            """);
        }
    }

    private void ensureParentDirectory(Path path) throws SQLException {
        Path parent = path.toAbsolutePath().normalize().getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new SQLException("Failed to create parent directory for database: " + path, e);
            }
        }
    }
}
