package com.sqlai.core.db;

import java.sql.Connection;
import java.sql.SQLException;

import com.sqlai.core.db.dto.ConnectionConfig;

public class TransactionManager {


    private Connection connection;
    private DatabaseProvider provider;

    private volatile boolean autoCommit = true;
    private boolean shutdown;
    private String database;

    public synchronized void switchDatabase(DatabaseProvider next, ConnectionConfig config, String name) throws SQLException {
        if (shutdown || !autoCommit) throw new SQLException("Finish the current transaction before switching.");
        replaceConnection(next, config, name);
    }

    public synchronized void shutdown() {
        shutdown = true;
        close();
    }

    public synchronized void reconnect(DatabaseProvider provider, ConnectionConfig config) throws SQLException {
        if (!autoCommit) {
            throw new SQLException("Commit or roll back and enable Auto-Commit before reconnecting.");
        }
        switchDatabase(provider, config, database);
    }

    public synchronized Connection getConnection(
            DatabaseProvider newProvider,
            ConnectionConfig config) throws SQLException {

        if (shutdown) throw new SQLException("SQL session closed");
        if (connection == null
                || connection.isClosed()
                || !connection.isValid(2)
                || provider != newProvider) {

            if (!autoCommit && connection != null) {
                throw new SQLException("The manual transaction lost its connection. Enable Auto-Commit and reconnect.");
            }
            replaceConnection(newProvider, config, database);
        }

        return connection;
    }

    private void replaceConnection(DatabaseProvider next, ConnectionConfig config, String name) throws SQLException {
        Connection replacement = next.openDatabase(config, name, true);
        try {
            replacement.setAutoCommit(autoCommit);
        } catch (SQLException e) {
            replacement.close();
            throw e;
        }
        close();
        connection = replacement;
        provider = next;
        database = name;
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

    public boolean isAutoCommit() {
        return autoCommit;
    }

    public synchronized void close() {

        if (connection != null) {
            try {
                if (!connection.isClosed()) {
                    try {
                        if (!connection.getAutoCommit()) connection.rollback();
                    } finally {
                        connection.close();
                    }
                }
            } catch (SQLException e) {
                com.sqlai.core.logging.LogCategory.SQL.error("Could not close SQL session", e);
            }
        }

        connection = null;
        provider = null;
        database = null;
    }

    private void checkConnection() throws SQLException {

        if (connection == null || connection.isClosed()) {
            throw new SQLException(
                "No active database connection. Please connect first."
            );
        }
    }
}
