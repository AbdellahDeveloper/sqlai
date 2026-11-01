package com.sqlai.core.project.database;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;

public interface ProjectDatabaseConnectionFactory {
    Connection getConnection(Path databasePath) throws SQLException;
}
