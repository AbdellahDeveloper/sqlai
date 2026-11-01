package com.sqlai.core.db.exception;

import java.sql.SQLException;

public class PostgreSqlDatabaseExceptionHandler extends DatabaseExceptionHandler {

    public PostgreSqlDatabaseExceptionHandler() {
        super("PostgreSQL");
    }

    public PostgreSqlDatabaseExceptionHandler(Exception exception) {
        super("PostgreSQL", exception);
    }

    @Override
    public String getMessage(Exception e) {
        this.lastException = e;
        if (e == null) {
            return "An unknown error occurred while connecting to PostgreSQL.";
        }

        if (e instanceof SQLException sqlEx) {
            String sqlState = sqlEx.getSQLState() != null ? sqlEx.getSQLState() : "";
            String details = sqlEx.getMessage() != null ? sqlEx.getMessage().trim() : "No details available";

            if ("28P01".equalsIgnoreCase(sqlState)) {
                return "PostgreSQL Authentication Failed: Invalid password.\n" + details;
            } else if ("28000".equalsIgnoreCase(sqlState)) {
                return "PostgreSQL Authorization Failed: Role or user does not exist or access is denied.\n" + details;
            } else if ("3D000".equalsIgnoreCase(sqlState)) {
                return "PostgreSQL Database Not Found: The specified database does not exist.\n" + details;
            } else if ("08001".equalsIgnoreCase(sqlState) || "08006".equalsIgnoreCase(sqlState) || details.contains("Connection refused")) {
                return "PostgreSQL Connection Refused: Unable to reach PostgreSQL server on specified host/port.\n" + details;
            }
            return "Failed to connect to PostgreSQL:\n" + details;
        }

        return "An unexpected error occurred while connecting to PostgreSQL:\n" + e.getMessage();
    }
}
