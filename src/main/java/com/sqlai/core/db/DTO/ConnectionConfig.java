package com.sqlai.core.db.DTO;

public class ConnectionConfig {

    private final String host;
    private final int port;
    private final String database;
    private final String username;
    private final boolean hasPassword;
    private final String password;
    private final String connectionString;

    public ConnectionConfig(String host, int port, String database, String username, boolean hasPassword, String password) {
        this.host = host;
        this.port = port;
        this.database = database;
        this.username = username;
        this.hasPassword = hasPassword;
        this.password = password;
        this.connectionString = null;
    }

    public ConnectionConfig(String connectionString) {
        this.host = null;
        this.port = 0;
        this.database = null;
        this.username = null;
        this.hasPassword = false;
        this.password = null;
        this.connectionString = connectionString;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getDatabase() {
        return database;
    }

    public String getUsername() {
        return username;
    }

    public boolean hasPassword() {
        return hasPassword;
    }

    public String getPassword() {
        return password;
    }

    public String getConnectionString() {
        return connectionString;
    }

    public boolean isConnectionString() {
        return connectionString != null && !connectionString.isBlank();
    }

    @Override
    public String toString() {
        if (isConnectionString()) {
            return "ConnectionConfig[connectionString=" + connectionString + "]";
        }
        return "ConnectionConfig[host=" + host + ", port=" + port + ", database=" + database
                + ", username=" + username + ", hasPassword=" + hasPassword + "]";
    }
}