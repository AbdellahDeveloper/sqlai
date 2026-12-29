package com.sqlai.core.db.exception;

import static com.sqlai.core.logging.LogCategory.CONNECTION;

import java.sql.SQLException;

import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;

public class DatabaseExceptionHandler implements IDatabaseExceptionHandler {

    protected final String providerName;
    protected Exception lastException;

    public DatabaseExceptionHandler(String providerName) {
        this.providerName = providerName != null ? providerName : "Database";
    }

    public DatabaseExceptionHandler(String providerName, Exception exception) {
        this.providerName = providerName != null ? providerName : "Database";
        this.lastException = exception;
    }

    public DatabaseExceptionHandler() {
        this("Database");
    }

    @Override
    public void show(Exception e) {
        this.lastException = e;
        String message = getMessage(e);
        // ConnectionLog.open already logged this failure with the server it tried, so only show the popup.
        AlertNotificationService.getInstance().display(NotificationType.ERROR, message, e);
    }

    @Override
    public void show() {
        if (this.lastException != null) {
            show(this.lastException);
        } else {
            AlertNotificationService.getInstance().show(CONNECTION,
                NotificationType.ERROR,
                "An unexpected database error occurred on " + providerName + "."
            );
        }
    }

    @Override
    public String getMessage(Exception e) {
        this.lastException = e;
        if (e == null) {
            return "An unknown error occurred while connecting to " + providerName + ".";
        }

        if (e instanceof SQLException sqlEx) {
            String details = sqlEx.getMessage() != null ? sqlEx.getMessage().trim() : "No details available";
            return "Failed to connect to " + providerName + ":\n" + details;
        }

        return "An unexpected error occurred while connecting to " + providerName + ":\n" + e.getMessage();
    }

    @Override
    public String getMessage() {
        return getMessage(this.lastException);
    }
}
