package com.sqlai.core.db;

import java.sql.Connection;
import java.sql.SQLException;

import com.sqlai.core.db.dto.ConnectionConfig;

public class TransactionManager {

	
    private Connection connection;
    private DatabaseProvider provider;

    private boolean autoCommit = true;

    public synchronized Connection getConnection(
            DatabaseProvider newProvider,
            ConnectionConfig config) throws SQLException {

        if (connection == null
                || connection.isClosed()
                || !connection.isValid(2)
                || provider != newProvider) {

            close();

            provider = newProvider;
            connection = provider.createScriptConnection(config);

            
            connection.setAutoCommit(autoCommit);
        }

        return connection;
    }

    public synchronized void setAutoCommit(boolean enabled)
            throws SQLException {

        if (connection != null && !connection.isClosed()) {
            connection.setAutoCommit(enabled);
        }

        autoCommit = enabled;
    }

    public synchronized void commit() throws SQLException {
        checkConnection();
        connection.commit();
    }

    
    public synchronized void rollback() throws SQLException {
        checkConnection();
        connection.rollback();
    }

    public synchronized boolean isAutoCommit() {
        return autoCommit;
    }

    public synchronized void close() {

        if (connection != null) {
            try {
                if (!connection.isClosed()) {
                    connection.close();
                }
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }

        connection = null;
        provider = null;
    }

    private void checkConnection() throws SQLException {

        if (connection == null || connection.isClosed()) {
            throw new SQLException(
                "No active database connection. Please connect first."
            );
        }
    }
}