package com.sqlai.core.db;

import java.sql.Connection;
import java.sql.SQLException;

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
}

