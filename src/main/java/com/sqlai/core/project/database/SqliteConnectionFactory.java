package com.sqlai.core.project.database;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;

public class SqliteConnectionFactory implements ProjectDatabaseConnectionFactory {

    private static final String SQLITE_JDBC_PREFIX = "jdbc:sqlite:";

    @Override
    public Connection getConnection(Path databasePath) throws SQLException {
        Objects.requireNonNull(databasePath, "Database path cannot be null");
        String url = SQLITE_JDBC_PREFIX + databasePath.toAbsolutePath().normalize().toString();
        return DriverManager.getConnection(url);
    }
}
