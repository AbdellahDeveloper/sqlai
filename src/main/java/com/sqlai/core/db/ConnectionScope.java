package com.sqlai.core.db;

import static com.sqlai.core.logging.LogCategory.CONNECTION;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ConnectionScope implements AutoCloseable {
    private final Set<Lease> active = new HashSet<>();
    private boolean closed;

    public synchronized Lease track(Connection connection) throws SQLException {
        if (closed) {
            connection.close();
            throw new SQLException("Connection scope closed");
        }
        Lease lease = new Lease(connection);
        active.add(lease);
        return lease;
    }

    @Override
    public void close() {
        List<Lease> remaining;
        synchronized (this) {
            closed = true;
            remaining = List.copyOf(active);
        }
        for (Lease lease : remaining) {
            try {
                lease.close();
            } catch (SQLException ex) {
                CONNECTION.error("Could not close database connection", ex);
            }
        }
    }

    public final class Lease implements AutoCloseable {
        private final Connection connection;

        private Lease(Connection connection) {
            this.connection = connection;
        }

        public Connection connection() {
            return connection;
        }

        @Override
        public void close() throws SQLException {
            synchronized (ConnectionScope.this) {
                if (!active.remove(this)) return;
            }
            connection.close();
        }
    }
}
