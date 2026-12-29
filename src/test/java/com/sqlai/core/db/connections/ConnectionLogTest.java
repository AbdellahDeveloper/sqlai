package com.sqlai.core.db.connections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.provider.MySqlProvider;
import com.sqlai.core.db.provider.PostgreSqlProvider;
import com.sqlai.core.logging.LogCategory;
import com.sqlai.core.logging.LogStore;
import com.sqlai.core.logging.Logger;

class ConnectionLogTest {

    @BeforeEach
    void clearLog() {
        LogStore.session().clear();
    }

    @Test
    void describesHostConnectionWithoutPassword() {
        var config = new ConnectionConfig("localhost", 3307, "sqlai_db", "sqlai", true, "s3cretPass");

        assertEquals("MySQL sqlai@localhost:3307/sqlai_db", ConnectionLog.describe(new MySqlProvider(), config));
    }

    @Test
    void describesConnectionStringWithoutCredentials() {
        var withUserInfo = new ConnectionConfig("jdbc:mysql://root:s3cretPass@db.local:3306/shop?useSSL=false");
        var withParams = new ConnectionConfig("jdbc:postgresql://localhost:5432/sqlai_db?user=sqlai&password=s3cretPass");

        assertEquals("MySQL db.local:3306/shop", ConnectionLog.describe(new MySqlProvider(), withUserInfo));
        assertEquals("PostgreSQL localhost:5432/sqlai_db", ConnectionLog.describe(new PostgreSqlProvider(), withParams));
    }

    @Test
    void failedConnectionIsLoggedOnceUnderConnectionAndRethrown() {
        var config = new ConnectionConfig("localhost", 3307, "sqlai_db", "sqlai", true, "s3cretPass");
        var denied = new SQLException("Access denied for user 'sqlai' (password s3cretPass)", "28000", 1045);

        var thrown = assertThrows(SQLException.class,
                () -> ConnectionLog.open(new MySqlProvider(), config, () -> { throw denied; }));

        assertSame(denied, thrown);
        var entries = LogStore.session().snapshot();
        assertEquals(1, entries.size());
        var entry = entries.getFirst();
        assertEquals(LogCategory.CONNECTION, entry.category());
        assertEquals(Logger.Level.ERROR, entry.level());
        assertEquals("Could not connect to MySQL", entry.message());
        assertTrue(entry.details().startsWith("MySQL sqlai@localhost:3307/sqlai_db - "), entry.details());
        assertTrue(entry.details().endsWith("Check your database credentials - SQLState 28000 - Code 1045"), entry.details());
        assertFalse(entry.summary().contains("s3cretPass"), entry.summary());
    }
}
