package com.sqlai.core.logging;

import com.sqlai.core.messages.UserMessages;
import java.sql.SQLException;

@FunctionalInterface
public interface Logger extends UserMessages {
    enum Level { INFO, SUCCESS, WARNING, ERROR }

    void log(Level level, String message, String details);

    default void info(String message) { info(message, ""); }
    default void success(String message) { success(message, ""); }
    default void warning(String message) { warning(message, ""); }
    default void error(String message) { log(Level.ERROR, message, ""); }
    default void info(String message, String details) { log(Level.INFO, message, details); }
    default void success(String message, String details) { log(Level.SUCCESS, message, details); }
    default void warning(String message, String details) { log(Level.WARNING, message, details); }
    default void error(String message, Throwable failure) { log(Level.ERROR, message, diagnostic(failure)); }

    static String diagnostic(Throwable failure) {
        if (failure == null) {
            return "";
        }
        Throwable cause = failure;
        for (int i = 0; i < 8 && cause.getCause() != null && !(cause instanceof SQLException); i++) {
            cause = cause.getCause();
        }
        if (cause instanceof SQLException sql) {
            String state = sql.getSQLState();
            String hint = switch (state == null || state.length() < 2 ? "" : state.substring(0, 2)) {
                case "08" -> "Check the server address and network connection";
                case "23" -> "Check unique keys, required values and foreign keys";
                case "28" -> "Check your database credentials";
                case "3D" -> "Check the selected database";
                case "40" -> "The transaction was rolled back";
                case "42" -> "Check SQL syntax, object names and permissions";
                default -> "Database operation failed";
            };
            return hint + " - SQLState " + (state == null ? "unknown" : state) + " - Code " + sql.getErrorCode();
        }
        return cause.getClass().getSimpleName();
    }
}
