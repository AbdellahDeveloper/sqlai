package com.sqlai.core.db.connections;

import static com.sqlai.core.logging.LogCategory.CONNECTION;

import java.net.URI;
import java.sql.Connection;
import java.sql.SQLException;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.logging.Logger;

/**
 * Connection entries for the Log tab's "Connection" category.
 *
 * Every connection the app opens goes through {@link #open}, so a failed connection is logged
 * exactly once here, with the server it tried, whichever feature asked for it (navigator, SQL editor,
 * table view, autocomplete or the assistant). Features still log what they could not do in their own category.
 *
 * Never log a {@link ConnectionConfig} directly: its toString() can contain a password. Use {@link #describe}.
 */
public final class ConnectionLog {

    @FunctionalInterface
    public interface Connector {
        Connection connect() throws SQLException;
    }

    private ConnectionLog() {
    }

    /** Opens a connection; if it fails, logs one Connection error naming the server, then rethrows. */
    public static Connection open(DatabaseProvider provider, ConnectionConfig config, Connector connector)
            throws SQLException {
        long start = System.nanoTime();
        try {
            return connector.connect();
        } catch (SQLException | RuntimeException e) {
            CONNECTION.log(Logger.Level.ERROR, "Could not connect to " + displayName(provider),
                    describe(provider, config) + " - " + elapsedMs(start) + " ms - " + Logger.diagnostic(e));
            throw e;
        }
    }

    /** Logs which server is being tested, then runs the provider's connection test (which logs the result). */
    public static boolean test(DatabaseProvider provider, ConnectionConfig config) {
        CONNECTION.info("Testing connection", describe(provider, config));
        return provider.testConnection(config);
    }

    /** e.g. "MySQL sqlai@localhost:3307/sqlai_db". Never includes a password or a raw connection string. */
    public static String describe(DatabaseProvider provider, ConnectionConfig config) {
        String name = displayName(provider);
        if (config == null) {
            return name;
        }
        if (config.isConnectionString()) {
            return name + " " + describeUrl(config.getConnectionString());
        }
        StringBuilder text = new StringBuilder(name).append(' ');
        if (config.getUsername() != null && !config.getUsername().isBlank()) {
            text.append(config.getUsername()).append('@');
        }
        text.append(config.getHost()).append(':').append(config.getPort());
        if (config.getDatabase() != null && !config.getDatabase().isBlank()) {
            text.append('/').append(config.getDatabase());
        }
        return text.toString();
    }

    /** e.g. "server 8.0.40", read from the open connection without a round trip. */
    public static String serverVersion(Connection connection) {
        try {
            return "server " + connection.getMetaData().getDatabaseProductVersion();
        } catch (SQLException | RuntimeException e) {
            return "server version unknown";
        }
    }

    private static String displayName(DatabaseProvider provider) {
        return provider != null ? provider.getDisplayName() : "database";
    }

    /** Host, port and database of a JDBC URL; credentials and parameters are dropped. */
    private static String describeUrl(String url) {
        try {
            URI uri = URI.create(url.strip().replaceFirst("^jdbc:", ""));
            if (uri.getHost() == null) {
                return "(connection string)";
            }
            String path = uri.getPath() != null ? uri.getPath() : "";
            return uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "") + path;
        } catch (IllegalArgumentException e) {
            return "(connection string)";
        }
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
