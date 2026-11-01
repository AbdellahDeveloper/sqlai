package com.sqlai.core.project.database;

import java.nio.file.Path;
import java.sql.SQLException;

public interface ProjectDatabaseInitializer {
    void initialize(Path databasePath) throws SQLException;
    void initializeIndex(Path indexPath) throws SQLException;
}
