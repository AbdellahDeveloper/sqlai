package com.sqlai.core.ui.components.tableview;

import com.sqlai.core.ui.components.tableview.dialect.DefaultDialectStrategy;
import com.sqlai.core.ui.components.tableview.model.DataQueryRequest;
import com.sqlai.core.ui.components.tableview.model.QueryResult;
import com.sqlai.core.ui.components.tableview.service.TableDataService;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TableDataServiceTest {

    @Test
    void testFetchDataWithQualifiedSchemaAndPrimaryKeys() throws Exception {
        try (Connection setupConn = DriverManager.getConnection("jdbc:sqlite:file:tabledataservice_test?mode=memory&cache=shared");
             Statement stmt = setupConn.createStatement()) {
            stmt.execute("CREATE TABLE items (id INTEGER PRIMARY KEY, name TEXT)");
            stmt.execute("INSERT INTO items (id, name) VALUES (1, 'alpha'), (2, 'beta')");

            TableDataService service = new TableDataService(() ->
                    DriverManager.getConnection("jdbc:sqlite:file:tabledataservice_test?mode=memory&cache=shared"));

            DataQueryRequest request = DataQueryRequest.builder()
                    .tableName("items")
                    .schemaName("main")
                    .limit(50)
                    .offset(0)
                    .build();

            QueryResult result = service.fetchData(request, new DefaultDialectStrategy()).get();
            assertEquals(2, result.totalRowCount());
            assertEquals(2, result.rows().size());
            assertEquals(2, result.columns().size());
            assertTrue(result.columns().get(0).isPrimaryKey());
            assertFalse(result.columns().get(1).isPrimaryKey());
        }
    }

    @Test
    void testReadResultSetFromQuery() throws Exception {
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite::memory:");
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE users (id INTEGER, username TEXT)");
            stmt.execute("INSERT INTO users (id, username) VALUES (1, 'alice'), (2, 'bob')");

            try (ResultSet rs = stmt.executeQuery("SELECT id, username FROM users ORDER BY id")) {
                QueryResult result = TableDataService.readResultSet(rs, Set.of(), 5L, System.currentTimeMillis());
                assertEquals(2, result.totalRowCount());
                assertEquals(2, result.columns().size());
                assertEquals("id", result.columns().get(0).getName());
                assertEquals("username", result.columns().get(1).getName());
                assertEquals("alice", result.rows().get(0).getValue(1));
                assertEquals("bob", result.rows().get(1).getValue(1));
            }
        }
    }
}
