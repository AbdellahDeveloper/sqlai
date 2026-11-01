package com.sqlai.core.db.exception;

import java.sql.SQLException;

public class MySqlDatabaseExceptionHandler extends DatabaseExceptionHandler {

    public MySqlDatabaseExceptionHandler() {
        super("MySQL");
    }

    public MySqlDatabaseExceptionHandler(Exception exception) {
        super("MySQL", exception);
    }

    @Override
    public String getMessage(Exception e) {
        this.lastException = e;
        if (e == null) {
            return "An unknown error occurred while connecting to MySQL.";
        }

        if (e instanceof SQLException sqlEx) {
            int errorCode = sqlEx.getErrorCode();
            String sqlState = sqlEx.getSQLState() != null ? sqlEx.getSQLState() : "";
            String details = sqlEx.getMessage() != null ? sqlEx.getMessage().trim() : "No details available";

            if (errorCode == 1045 || "28000".equals(sqlState)) {
                return "MySQL Authentication Failed: Invalid username or password.\n" + details;
            } else if (errorCode == 1049 || "42000".equals(sqlState)) {
                return "MySQL Database Not Found: The specified database does not exist.\n" + details;
            } else if (errorCode == 0 || "08S01".equalsIgnoreCase(sqlState) || details.contains("Communications link failure")) {
                return "MySQL Connection Refused: Unable to connect to host/port. Ensure MySQL server is running.\n" + details;
            }
            return "Failed to connect to MySQL:\n" + details;
        }

        return "An unexpected error occurred while connecting to MySQL:\n" + e.getMessage();
    }
}
