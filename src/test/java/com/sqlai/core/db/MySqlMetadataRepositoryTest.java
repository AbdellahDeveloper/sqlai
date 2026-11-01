package com.sqlai.core.db;

import com.sqlai.core.db.provider.MySqlProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class MySqlMetadataRepositoryTest {

    private Connection connection;
    private MySqlMetadataRepository repository;

    @BeforeEach
    void setUp() throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        repository = new MySqlMetadataRepository(connection);
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
    }

    @Test
    @DisplayName("Test MySqlMetadataRepository recognizes MySQL system databases")
    void testIsSystemDatabase() {
        assertTrue(repository.isSystemDatabase("mysql"));
        assertTrue(repository.isSystemDatabase("information_schema"));
        assertTrue(repository.isSystemDatabase("performance_schema"));
        assertTrue(repository.isSystemDatabase("sys"));
        assertTrue(repository.isSystemDatabase("MYSQL"));
        assertFalse(repository.isSystemDatabase("my_application_db"));
        assertFalse(repository.isSystemDatabase("ecommerce"));
    }

    @Test
    @DisplayName("Test MySqlProvider creates MySqlMetadataRepository instance")
    void testProviderIntegration() {
        MySqlProvider provider = new MySqlProvider();
        MetadataRepository repo = provider.createMetadataRepository(connection);
        assertNotNull(repo);
        assertInstanceOf(MySqlMetadataRepository.class, repo);
        assertSame(repo.getConnection(), connection);

        MetadataRepository repoFromGetter = provider.getMetadataRepository(connection);
        assertNotNull(repoFromGetter);
        assertInstanceOf(MySqlMetadataRepository.class, repoFromGetter);
    }
}
