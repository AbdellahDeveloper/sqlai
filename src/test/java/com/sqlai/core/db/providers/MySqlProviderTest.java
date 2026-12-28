package com.sqlai.core.db.providers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.mysql.cj.conf.ConnectionUrl;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.provider.MySqlProvider;

class MySqlProviderTest {

    private static final String HOST = "localhost";
    private static final int PORT = Integer.parseInt(System.getenv().getOrDefault("SQLAI_TEST_MYSQL_PORT", "3306"));
    private static final String DATABASE = "sqlai_db";
    private static final String USERNAME = "sqlai";
    private static final String PASSWORD = System.getenv().getOrDefault("SQLAI_TEST_DB_PASSWORD", "sqlai");

    private MySqlProvider provider;

    @BeforeEach
    void setUp() {
        provider = new MySqlProvider();
    }

    @Test
    @DisplayName("Test MySqlProvider getId")
    void testGetId() {
        assertEquals("mysql", provider.getId());
    }

    @Test
    @DisplayName("Test MySqlProvider getDisplayName")
    void testGetDisplayName() {
        assertEquals("MySQL", provider.getDisplayName());
    }

    @Test
    @DisplayName("Test MySqlProvider getDefaultPort")
    void testGetDefaultPort() {
        assertEquals(3306, provider.getDefaultPort());
    }

    @Test
    @DisplayName("Test MySqlProvider getDefaultUsername")
    void testGetDefaultUsername() {
        assertEquals("root", provider.getDefaultUsername());
    }

    @Test
    @DisplayName("Test MySqlProvider getConnectionStringTemplate")
    void testGetConnectionStringTemplate() {
        String template = provider.getConnectionStringTemplate();
        assertNotNull(template);
        assertTrue(template.contains("{host}"));
        assertTrue(template.contains("{port}"));
        assertTrue(template.contains("{database}"));
    }

    @Test
    @DisplayName("Test MySqlProvider createConnection with host and port parameters")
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
    @DisplayName("Test MySqlProvider createConnection with connection string")
    void testCreateConnectionWithConnectionString() throws SQLException {
        ensureDatabaseReachable();

        String connectionUrl = "jdbc:mysql://" + USERNAME + ":" + PASSWORD + "@" + HOST + ":" + PORT + "/" + DATABASE;
        ConnectionConfig config = new ConnectionConfig(connectionUrl);
        try (Connection connection = provider.createConnection(config)) {
            assertNotNull(connection, "Connection should not be null");
            assertFalse(connection.isClosed(), "Connection should be open");
        }
    }

    @Test
    @DisplayName("Test MySqlProvider createMetadataRepository")
    void testCreateMetadataRepository() throws SQLException {
        ensureDatabaseReachable();

        ConnectionConfig config = new ConnectionConfig(HOST, PORT, DATABASE, USERNAME, true, PASSWORD);
        try (Connection connection = provider.createConnection(config)) {
            com.sqlai.core.db.MetadataRepository metadataRepo = provider.createMetadataRepository(connection);
            assertNotNull(metadataRepo);
            assertTrue(metadataRepo instanceof com.sqlai.core.db.MySqlMetadataRepository);
        }
    }

    @Test
    @DisplayName("Test MySqlProvider enables allowMultiQueries only for script connections on parameter config")
    void testBuildConnectionPropertiesForParameters() {
        ConnectionConfig config = new ConnectionConfig(HOST, PORT, DATABASE, USERNAME, true, PASSWORD);
        String url = provider.buildConnectionUrl(config);
        Properties standardProperties = provider.buildConnectionProperties(config, false);
        Properties scriptProperties = provider.buildConnectionProperties(config, true);

        assertEquals("jdbc:mysql://localhost:" + PORT + "/sqlai_db", url);
        assertNull(standardProperties.getProperty("allowMultiQueries"));
        assertEquals("true", scriptProperties.getProperty("allowMultiQueries"));
        assertEquals(USERNAME, scriptProperties.getProperty("user"));
        assertEquals(PASSWORD, scriptProperties.getProperty("password"));

        ConnectionUrl parsed = ConnectionUrl.getConnectionUrlInstance(url, scriptProperties);
        assertEquals("true", parsed.getOriginalProperties().get("allowMultiQueries"));
    }

    @Test
    @DisplayName("Test MySqlProvider enables allowMultiQueries for script connections without clobbering credentials")
    void testBuildConnectionPropertiesForConnectionString() {
        String connectionUrl = "jdbc:mysql://" + USERNAME + ":" + PASSWORD + "@" + HOST + ":" + PORT + "/" + DATABASE;
        ConnectionConfig config = new ConnectionConfig(connectionUrl);
        String url = provider.buildConnectionUrl(config);
        Properties standardProperties = provider.buildConnectionProperties(config, false);
        Properties scriptProperties = provider.buildConnectionProperties(config, true);

        assertEquals(connectionUrl, url);
        assertNull(standardProperties.getProperty("allowMultiQueries"));
        assertEquals("true", scriptProperties.getProperty("allowMultiQueries"));
        assertFalse(scriptProperties.containsKey("user"));
        assertFalse(scriptProperties.containsKey("password"));

        ConnectionUrl parsed = ConnectionUrl.getConnectionUrlInstance(url, scriptProperties);
        assertEquals("true", parsed.getOriginalProperties().get("allowMultiQueries"));
        assertEquals(USERNAME, parsed.getMainHost().getUser());
        assertEquals(PASSWORD, parsed.getMainHost().getPassword());
    }

    @Test
    @DisplayName("Test MySqlProvider executes multi-statement script at once")
    void testExecuteMultiStatementScript() throws SQLException {
        ensureDatabaseReachable();

        ConnectionConfig config = new ConnectionConfig(HOST, PORT, DATABASE, USERNAME, true, PASSWORD);
        try (Connection connection = provider.createScriptConnection(config)) {
            provider.executeScript(
                    connection,
                    "CREATE TEMPORARY TABLE tmp_multi_test (id INT PRIMARY KEY); " +
                            "INSERT INTO tmp_multi_test (id) VALUES (1);");
        }
    }

    private void ensureDatabaseReachable() {
        boolean reachable = isPortReachable(HOST, PORT);
        if (!reachable) {
            System.out.println("================================================================================");
            System.out.println("[NOTICE] No MySQL database existing on port " + PORT + "!");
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
