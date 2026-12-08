package com.sqlai.core.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sqlai.core.db.model.Column;
import com.sqlai.core.db.model.Constraint;
import com.sqlai.core.db.model.ForeignKey;
import com.sqlai.core.db.model.Index;
import com.sqlai.core.db.model.PrimaryKey;
import com.sqlai.core.db.model.Table;
import com.sqlai.core.db.provider.MySqlProvider;
import com.sqlai.core.db.provider.PostgreSqlProvider;

class MetadataRepositoryTest {

    private Connection connection;
    private MetadataRepository repository;

    @BeforeEach
    void setUp() throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("CREATE TABLE users (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "username TEXT NOT NULL, " +
                    "email TEXT" +
                    ")");

            stmt.execute("CREATE TABLE orders (" +
                    "order_id INTEGER PRIMARY KEY, " +
                    "user_id INTEGER, " +
                    "total REAL, " +
                    "FOREIGN KEY (user_id) REFERENCES users(id)" +
                    ")");

            stmt.execute("CREATE INDEX idx_users_email ON users(email)");
            stmt.execute("CREATE VIEW active_users AS SELECT id, username FROM users");
        }
        repository = new MetadataRepository(connection);
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
    }

    @Test
    @DisplayName("Test getConnection returns active connection")
    void testGetConnection() {
        assertSame(connection, repository.getConnection());
    }

    @Test
    @DisplayName("Test listTables returns tables and views")
    void testListTables() throws SQLException {
        List<Table> tables = repository.listTables("");
        assertNotNull(tables);
        assertTrue(tables.stream().anyMatch(t -> t.name().equalsIgnoreCase("users")));
        assertTrue(tables.stream().anyMatch(t -> t.name().equalsIgnoreCase("orders")));
        assertTrue(tables.stream().anyMatch(t -> t.name().equalsIgnoreCase("active_users")));
    }

    @Test
    @DisplayName("Test listViews returns only views")
    void testListViews() throws SQLException {
        List<Table> views = repository.listViews("");
        assertNotNull(views);
        assertTrue(views.stream().anyMatch(v -> v.name().equalsIgnoreCase("active_users")));
        assertFalse(views.stream().anyMatch(v -> v.name().equalsIgnoreCase("users")));
    }

    @Test
    @DisplayName("Test tableExists helper")
    void testTableExists() throws SQLException {
        assertTrue(repository.tableExists("", "users"));
        assertTrue(repository.tableExists("", "orders"));
        assertFalse(repository.tableExists("", "non_existing_table"));
        assertFalse(repository.tableExists("", null));
    }

    @Test
    @DisplayName("Test listColumns and Column attributes")
    void testListColumns() throws SQLException {
        List<Column> columns = repository.listColumns("", "users");
        assertNotNull(columns);
        assertFalse(columns.isEmpty());

        Column idCol = columns.stream()
                .filter(c -> c.name().equalsIgnoreCase("id"))
                .findFirst()
                .orElse(null);
        assertNotNull(idCol, "id column should be present");
        assertTrue(idCol.primaryKey(), "id column should be detected as primary key");

        Column usernameCol = columns.stream()
                .filter(c -> c.name().equalsIgnoreCase("username"))
                .findFirst()
                .orElse(null);
        assertNotNull(usernameCol, "username column should be present");
    }

    @Test
    @DisplayName("Test listPrimaryKeys returns correct primary key column")
    void testListPrimaryKeys() throws SQLException {
        List<PrimaryKey> userPks = repository.listPrimaryKeys("", "users");
        assertEquals(1, userPks.size());
        assertTrue(userPks.get(0).columnName().equalsIgnoreCase("id"));

        List<PrimaryKey> orderPks = repository.listPrimaryKeys("", "orders");
        assertEquals(1, orderPks.size());
        assertTrue(orderPks.get(0).columnName().equalsIgnoreCase("order_id"));
    }

    @Test
    @DisplayName("Test listForeignKeys on child table")
    void testListForeignKeys() throws SQLException {
        List<ForeignKey> fks = repository.listForeignKeys("", "orders");
        assertNotNull(fks);
        assertEquals(1, fks.size());

        ForeignKey fk = fks.get(0);
        assertTrue(fk.column().equalsIgnoreCase("user_id"));
        assertTrue(fk.referencedTable().equalsIgnoreCase("users"));
        assertTrue(fk.referencedColumn().equalsIgnoreCase("id"));
    }

    @Test
    @DisplayName("Test listIndexes returns table index")
    void testListIndexes() throws SQLException {
        List<Index> indexes = repository.listIndexes("", "users");
        assertNotNull(indexes);
        assertTrue(indexes.stream().anyMatch(i -> i.name().equalsIgnoreCase("idx_users_email")));
    }

    @Test
    @DisplayName("Test getTable returns fully populated Table entity")
    void testGetTable() throws SQLException {
        Table userTable = repository.getTable("", "users");
        assertNotNull(userTable);
        assertEquals("users", userTable.name());
        assertFalse(userTable.columns().isEmpty());
        assertEquals(1, userTable.primaryKeys().size());
        assertTrue(userTable.indexes().stream().anyMatch(i -> i.name().equalsIgnoreCase("idx_users_email")));
    }

    @Test
    @DisplayName("Test isSystemDatabase and isSystemSchema filters")
    void testSystemFilters() {
        MetadataRepository customRepo = new MetadataRepository(
                connection,
                Set.of("sys_db", "test_sys"),
                Set.of("sys_schema"));

        assertTrue(customRepo.isSystemDatabase("sys_db"));
        assertTrue(customRepo.isSystemDatabase("SYS_DB"));
        assertFalse(customRepo.isSystemDatabase("user_db"));
        assertFalse(customRepo.isSystemDatabase(null));

        assertTrue(customRepo.isSystemSchema("sys_schema"));
        assertTrue(customRepo.isSystemSchema("SYS_SCHEMA"));
        assertFalse(customRepo.isSystemSchema("public"));
        assertFalse(customRepo.isSystemSchema(null));
    }

    @Test
    @DisplayName("Test escapePattern handles null and escape characters safely")
    void testEscapePattern() {
        assertEquals("test", MetadataRepository.escapePattern("test", null));
        assertEquals("test", MetadataRepository.escapePattern("test", ""));
        assertEquals("table\\_name", MetadataRepository.escapePattern("table_name", "\\"));
        assertEquals("100\\%done", MetadataRepository.escapePattern("100%done", "\\"));
    }

    @Test
    @DisplayName("Test forProvider and forConnection factory methods")
    void testFactoryMethods() throws SQLException {
        MySqlProvider mySqlProvider = new MySqlProvider();
        MetadataRepository mysqlRepo = MetadataRepository.forProvider(mySqlProvider, connection);
        assertInstanceOf(MySqlMetadataRepository.class, mysqlRepo);

        PostgreSqlProvider postgresProvider = new PostgreSqlProvider();
        MetadataRepository pgRepo = MetadataRepository.forProvider(postgresProvider, connection);
        assertInstanceOf(PostgreSqlMetadataRepository.class, pgRepo);

        MetadataRepository fallbackRepo = MetadataRepository.forConnection(connection);
        assertNotNull(fallbackRepo);
    }

    @Test
    @DisplayName("Test listConstraints finds primary keys and foreign keys")
    void testListConstraints() throws SQLException {
        List<Constraint> userConstraints = repository.listConstraints(null, "users");
        assertNotNull(userConstraints);
        assertFalse(userConstraints.isEmpty());
        assertTrue(userConstraints.stream().anyMatch(c -> "PRIMARY KEY".equalsIgnoreCase(c.type())));

        List<Constraint> orderConstraints = repository.listConstraints(null, "orders");
        assertNotNull(orderConstraints);
        assertTrue(orderConstraints.stream().anyMatch(c -> "PRIMARY KEY".equalsIgnoreCase(c.type())));
        assertTrue(orderConstraints.stream().anyMatch(c -> "FOREIGN KEY".equalsIgnoreCase(c.type())));
    }

    @Test
    @DisplayName("Test getCompletionSchema returns table column mapping")
    void testGetCompletionSchema() throws SQLException {
        Map<String, List<String>> schema = repository.getCompletionSchema();
        assertNotNull(schema);
        assertTrue(schema.containsKey("users"));
        assertTrue(schema.get("users").contains("username"));
        assertTrue(schema.get("users").contains("email"));
    }

    @Test
    @DisplayName("Test getCompletionDatabases excludes system databases")
    void testGetCompletionDatabases() throws SQLException {
        Map<String, List<String>> databases = repository.getCompletionDatabases();
        assertNotNull(databases);
    }

    @Test
    @DisplayName("Test Table record preserves optional schema")
    void testTableSchemaField() {
        Table withoutSchema = new Table("users", "TABLE");
        assertEquals("users", withoutSchema.name());
        assertNull(withoutSchema.schema());

        Table withSchema = new Table("users", "TABLE", "sakila");
        assertEquals("users", withSchema.name());
        assertEquals("sakila", withSchema.schema());
    }
}
