package com.sqlai.core.db;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sqlai.core.db.provider.PostgreSqlProvider;

class PostgreSqlMetadataRepositoryTest {

    private Connection connection;
    private PostgreSqlMetadataRepository repository;

    @BeforeEach
    void setUp() throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        repository = new PostgreSqlMetadataRepository(connection);
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
    }

    @Test
    @DisplayName("Test PostgreSqlMetadataRepository recognizes PostgreSQL system databases")
    void testIsSystemDatabase() {
        assertTrue(repository.isSystemDatabase("template0"));
        assertTrue(repository.isSystemDatabase("template1"));
        assertTrue(repository.isSystemDatabase("TEMPLATE0"));
        assertTrue(repository.isSystemDatabase("rdsadmin"));
        assertFalse(repository.isSystemDatabase("sqlai_db"));
        assertFalse(repository.isSystemDatabase("customer_db"));
    }

    @Test
    @DisplayName("Test PostgreSqlMetadataRepository recognizes PostgreSQL system schemas")
    void testIsSystemSchema() {
        assertTrue(repository.isSystemSchema("pg_catalog"));
        assertTrue(repository.isSystemSchema("information_schema"));
        assertTrue(repository.isSystemSchema("pg_toast"));
        assertTrue(repository.isSystemSchema("pg_temp_1"));
        assertTrue(repository.isSystemSchema("PG_CATALOG"));
        assertFalse(repository.isSystemSchema("public"));
        assertFalse(repository.isSystemSchema("custom_schema"));
    }

    @Test
    @DisplayName("Test PostgreSqlProvider csreate PostgreSqlMetadataRepository")
    void testProviderIntegration() {
        PostgreSqlProvider provider = new PostgreSqlProvider();
        MetadataRepository repo = provider.createMetadataRepository(connection);
        assertNotNull(repo);
        assertInstanceOf(PostgreSqlMetadataRepository.class, repo);
        assertSame(repo.getConnection(), connection);

        PostgreSqlProvider aliasProvider = new PostgreSqlProvider();
        MetadataRepository aliasRepo = aliasProvider.createMetadataRepository(connection);
        assertNotNull(aliasRepo);
        assertInstanceOf(PostgreSqlMetadataRepository.class, aliasRepo);

        PostgreSqlMetadataRepository aliasClassRepo = new PostgreSqlMetadataRepository(connection);
        assertNotNull(aliasClassRepo);
        assertInstanceOf(PostgreSqlMetadataRepository.class, aliasClassRepo);
    }

    @Test
    @DisplayName("Test DatabaseRegistry lookup for postgresql provider creates correct repository")
    void testDatabaseRegistryIntegration() {
        DatabaseProvider provider = DatabaseRegistry.getById("postgresql").orElseThrow();
        MetadataRepository repo = provider.createMetadataRepository(connection);
        assertNotNull(repo);
        assertInstanceOf(PostgreSqlMetadataRepository.class, repo);
    }
}
