package com.sqlai.core.db.provider;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.MetadataRepository;
import com.sqlai.core.db.MySqlMetadataRepository;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.exception.IDatabaseExceptionHandler;
import com.sqlai.core.db.exception.MySqlDatabaseExceptionHandler;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;

public class MySqlProvider implements DatabaseProvider {

    private final IDatabaseExceptionHandler exceptionHandler = new MySqlDatabaseExceptionHandler();

    @Override
    public String getId() {
        return "mysql";
    }

    @Override
    public String getDisplayName() {
        return "MySQL";
    }

    @Override
    public int getDefaultPort() {
        return 3306;
    }

    @Override
    public String getDefaultUsername() {
        return "root";
    }

    @Override
    public String getConnectionStringTemplate() {
        return "jdbc:mysql://{username}:{password}@{host}:{port}/{database}";
    }

    @Override
    public Connection createConnection(ConnectionConfig config) throws SQLException {
        if (config.isConnectionString()) {
            return DriverManager.getConnection(config.getConnectionString());
        }
        String db = config.getDatabase() != null ? config.getDatabase() : "";
        String url = "jdbc:mysql://" + config.getHost() + ":" + config.getPort() + "/" + db + "?allowMultiQueries=true";
        return DriverManager.getConnection(url, config.getUsername(), config.getPassword());
    }

    @Override
    public boolean testConnection(ConnectionConfig config) {
        long startTime = System.currentTimeMillis();
        try (Connection connection = createConnection(config)) {
            long latency = System.currentTimeMillis() - startTime;
            AlertNotificationService.getInstance().show(
                NotificationType.SUCCESS,
                "Successfully connected to MySQL database in " + latency + " ms."
            );
            return true;
        } catch (Exception e) {
            exceptionHandler.show(e);
            return false;
        }
    }

    @Override
    public MetadataRepository createMetadataRepository(Connection connection) {
        return new MySqlMetadataRepository(connection);
    }
}
