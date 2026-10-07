package com.isoi.sqlstudio.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public record ConnectionProfile(String host, String port, String database, String username, String password) {

    public String getJDBCUrl() {
        return "jdbc:mysql://" + host + ":" + port + "/" + database + "?connectTimeout=5000";
    }

    public Connection openConnection() throws SQLException {
        return DriverManager.getConnection(getJDBCUrl(), username, password);
    }

    @Override
    public String toString() {
        return "From ConnectionProfile: [ Host - " + host + "; Port - " + port + "; Database - " + database +"; Username - " + username + "; Password - ********]";
    }
}
