package com.sqlai.core.db;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.provider.MySqlProvider;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TransactionManagerTest {
    @Test
    void retainsSessionAndProtectsManualTransactionsOnReconnect() throws SQLException {
        var provider = new MySqlProvider() {
            @Override
            public Connection createScriptConnection(ConnectionConfig config) throws SQLException {
                return DriverManager.getConnection("jdbc:sqlite::memory:");
            }
        };
        var manager = new TransactionManager();
        var config = new ConnectionConfig("jdbc:sqlite::memory:");
        try {
            manager.setAutoCommit(false);
            var connection = manager.getConnection(provider, config);
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE items (id INTEGER)");
                manager.commit();
                statement.execute("INSERT INTO items VALUES (1)");
                assertThrows(SQLException.class, () -> manager.reconnect(provider, config));
                assertSame(connection, manager.getConnection(provider, config));
                manager.rollback();
                try (var rows = statement.executeQuery("SELECT COUNT(*) FROM items")) {
                    assertTrue(rows.next());
                    assertEquals(0, rows.getInt(1));
                }
            }
            manager.setAutoCommit(true);
            manager.reconnect(provider, config);
            assertTrue(connection.isClosed());
            assertFalse(manager.getConnection(provider, config).isClosed());
        } finally {
            manager.shutdown();
        }
        assertThrows(SQLException.class, () -> manager.getConnection(provider, config));
    }
}
