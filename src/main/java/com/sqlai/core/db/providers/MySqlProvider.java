package com.sqlai.core.db.providers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import com.sqlai.core.db.DTO.ConnectionConfig;
import com.sqlai.core.db.DatabaseProvider;

public class MySqlProvider implements DatabaseProvider {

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
        String url = "jdbc:mysql://" + config.getHost() + ":" + config.getPort() + "/" + db;
        return DriverManager.getConnection(url, config.getUsername(), config.getPassword());
    }
}
