package com.sqlai.core.db;

import java.sql.Connection;
import java.sql.SQLException;

import com.sqlai.core.db.DTO.ConnectionConfig;

public interface DatabaseProvider {
    String getId();
    String getDisplayName();
    int getDefaultPort();
    String getDefaultUsername();
    String getConnectionStringTemplate();

    Connection createConnection(ConnectionConfig config) throws SQLException;
}
