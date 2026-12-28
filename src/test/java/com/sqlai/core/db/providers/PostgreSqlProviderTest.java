package com.sqlai.core.db.providers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.sql.Connection;
import java.sql.SQLException;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.provider.PostgreSqlProvider;

class PostgreSqlProviderTest {

    private static final String HOST = "localhost";
    private static final int PORT = Integer.parseInt(System.getenv().getOrDefault("SQLAI_TEST_POSTGRESQL_PORT", "5432"));
    private static final String DATABASE = "sqlai_db";
    private static final String USERNAME = "sqlai";
    private static final String PASSWORD = System.getenv().getOrDefault("SQLAI_TEST_DB_PASSWORD", "sqlai");

    private PostgreSqlProvider provider;

    @BeforeEach
    void setUp() {
        provider = new PostgreSqlProvider();
    }

    @Test
    @DisplayName("Test PostgreSqlProvider getId")
    void testGetId() {
        assertEquals("postgresql", provider.getId());
    }

    @Test
    @DisplayName("Test PostgreSqlProvider getDisplayName")
    void testGetDisplayName() {
        assertEquals("PostgreSQL", provider.getDisplayName());
    }

    @Test
    @DisplayName("Test PostgreSqlProvider getDefaultPort")
    void testGetDefaultPort() {
        assertEquals(5432, provider.getDefaultPort());
    }

    @Test
    @DisplayName("Test PostgreSqlProvider getDefaultUsername")
    void testGetDefaultUsername() {
        assertEquals("postgres", provider.getDefaultUsername());
    }

    @Test
    @DisplayName("Test PostgreSqlProvider getConnectionStringTemplate")
    void testGetConnectionStringTemplate() {
        String template = provider.getConnectionStringTemplate();
        assertNotNull(template);
        assertTrue(template.contains("{host}"));
        assertTrue(template.contains("{port}"));
        assertTrue(template.contains("{database}"));
    }

    @Test
    @DisplayName("Test PostgreSqlProvider createConnection with host and port parameters")
    void testCreateConnectionWithParameters() throws SQLException {
        ensureDatabaseReachable();

        ConnectionConfig config = new ConnectionConfig(HOST, PORT, DATABASE, USERNAME, true, PASSWORD);
        try (Connection connection = provider.createConnection(config)) {
            assertNotNull(connection, "Connection should not be null");
            assertFalse(connection.isClosed(), "Connection should be open");
            assertTrue(connection.isValid(2), "Connection should be valid");
        }
    }

    @Test
    @DisplayName("Test PostgreSqlProvider createConnection with connection string")
    void testCreateConnectionWithConnectionString() throws SQLException {
        ensureDatabaseReachable();

        String connectionUrl = "jdbc:postgresql://" + HOST + ":" + PORT + "/" + DATABASE + "?user=" + USERNAME + "&password=" + PASSWORD;
        ConnectionConfig config = new ConnectionConfig(connectionUrl);
        try (Connection connection = provider.createConnection(config)) {
            assertNotNull(connection, "Connection should not be null");
            assertFalse(connection.isClosed(), "Connection should be open");
        }
    }

    @Test
    @DisplayName("Test PostgreSqlProvider createMetadataRepository")
    void testCreateMetadataRepository() throws SQLException {
        ensureDatabaseReachable();

        ConnectionConfig config = new ConnectionConfig(HOST, PORT, DATABASE, USERNAME, true, PASSWORD);
        try (Connection connection = provider.createConnection(config)) {
            com.sqlai.core.db.MetadataRepository metadataRepo = provider.createMetadataRepository(connection);
            assertNotNull(metadataRepo);
            assertTrue(metadataRepo instanceof com.sqlai.core.db.PostgreSqlMetadataRepository);
        }
    }

    private void ensureDatabaseReachable() {
        boolean reachable = isPortReachable(HOST, PORT);
        if (!reachable) {
            System.out.println("================================================================================");
            System.out.println("[NOTICE] No PostgreSQL database existing on port " + PORT + "!");
            System.out.println("Please run: docker compose -d up!");
            System.out.println("================================================================================");
        }
        Assumptions.assumeTrue(reachable,
                "No database existing on port " + PORT + ". Please run: docker compose -d up!");
    }

    private boolean isPortReachable(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 1000);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
