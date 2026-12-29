package com.sqlai.core.db;

import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConnectionScopeTest {
    @Test
    void closesOutstandingAndLateConnections() throws SQLException {
        var scope = new ConnectionScope();
        try (var active = DriverManager.getConnection("jdbc:sqlite::memory:");
             var late = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            var lease = scope.track(active);
            assertFalse(active.isClosed());
            scope.close();
            assertTrue(active.isClosed());
            lease.close();
            scope.close();
            assertThrows(SQLException.class, () -> scope.track(late));
            assertTrue(late.isClosed());
        }
    }
}
