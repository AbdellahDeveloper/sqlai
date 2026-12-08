package com.sqlai.core.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.exception.DatabaseExceptionHandler;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;

public interface DatabaseProvider {
    String getId();
    String getDisplayName();
    int getDefaultPort();
    String getDefaultUsername();
    String getConnectionStringTemplate();

    Connection createConnection(ConnectionConfig config) throws SQLException;

    default Connection createScriptConnection(ConnectionConfig config) throws SQLException {
        return createConnection(config);
    }

    default void executeScript(Connection connection, String script) throws SQLException {
        if (connection == null || script == null || script.isBlank()) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            drainResults(statement, statement.execute(script));
        }
    }

    static void drainResults(Statement statement, boolean hasResultSet) throws SQLException {
        while (hasResultSet || statement.getUpdateCount() != -1) {
            hasResultSet = statement.getMoreResults();
        }
    }

    default boolean testConnection(ConnectionConfig config) {
        long startTime = System.currentTimeMillis();
        try (Connection connection = createConnection(config)) {
            long latency = System.currentTimeMillis() - startTime;
            AlertNotificationService.getInstance().show(
                NotificationType.SUCCESS,
                "Connected to " + getDisplayName() + " successfully in " + latency + " ms."
            );
            return true;
        } catch (Exception e) {
            new DatabaseExceptionHandler(getDisplayName()).show(e);
            return false;
        }
    }

    MetadataRepository createMetadataRepository(Connection connection);

    default MetadataRepository getMetadataRepository(Connection connection) {
        return createMetadataRepository(connection);
    }

    default boolean supportsSchemas() {
        return false;
    }

    default List<String> listSchemas(MetadataRepository repo, String database) throws SQLException {
        if (!supportsSchemas() || repo == null) {
            return List.of();
        }
        return repo.listSchemas(database, false);
    }
}

