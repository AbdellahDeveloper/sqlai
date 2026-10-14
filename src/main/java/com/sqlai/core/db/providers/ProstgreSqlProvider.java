package com.sqlai.core.db.providers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.DTO.ConnectionConfig;

public class ProstgreSqlProvider implements DatabaseProvider {

    @Override
    public String getId() {
        return "postgresql";
    }

    @Override
    public String getDisplayName() {
        return "PostgreSQL";
    }

    @Override
    public int getDefaultPort() {
        return 5432;
    }

    @Override
    public String getDefaultUsername() {
        return "postgres";
    }

    @Override
    public String getConnectionStringTemplate() {
        return "jdbc:postgresql://{username}:{password}@{host}:{port}/{database}";
    }

    @Override
    public Connection createConnection(ConnectionConfig config) throws SQLException {
        if (config.isConnectionString()) {
            return DriverManager.getConnection(config.getConnectionString());
        }
        String db = config.getDatabase() != null ? config.getDatabase() : "";
        String url = "jdbc:postgresql://" + config.getHost() + ":" + config.getPort() + "/" + db;
        return DriverManager.getConnection(url, config.getUsername(), config.getPassword());
    }
}
