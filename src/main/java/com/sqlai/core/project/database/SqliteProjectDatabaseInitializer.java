package com.sqlai.core.project.database;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

public class SqliteProjectDatabaseInitializer implements ProjectDatabaseInitializer {

    private final ProjectDatabaseConnectionFactory connectionFactory;

    public SqliteProjectDatabaseInitializer() {
        this(new SqliteConnectionFactory());
    }

    public SqliteProjectDatabaseInitializer(ProjectDatabaseConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "Connection factory cannot be null");
    }

    @Override
    public void initialize(Path databasePath) throws SQLException {
        try (Connection connection = connectionFactory.getConnection(databasePath);
             Statement statement = connection.createStatement()) {

            statement.execute("""
                CREATE TABLE IF NOT EXISTS project_info (
                    id INTEGER PRIMARY KEY CHECK (id = 1),
                    name TEXT NOT NULL,
                    db_type TEXT,
                    host TEXT,
                    port INTEGER,
                    database_name TEXT,
                    username TEXT,
                    password TEXT,
                    connection_string TEXT,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                );
            """);
        }
    }

    @Override
    public void initializeIndex(Path indexPath) throws SQLException {
        try (Connection connection = connectionFactory.getConnection(indexPath);
             Statement statement = connection.createStatement()) {

            statement.execute("""
                CREATE TABLE IF NOT EXISTS projects (
                    name TEXT PRIMARY KEY,
                    username TEXT,
                    host TEXT,
                    port INTEGER,
                    db_type TEXT
                );
            """);
        }
    }
}
