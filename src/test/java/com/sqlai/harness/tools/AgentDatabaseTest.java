package com.sqlai.harness.tools;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.db.DatabaseRegistry;

class AgentDatabaseTest {
    @TempDir Path root;

    @Test
    void droppedReferencesAreRelativeScopedAndDeduplicated() throws Exception {
        var folder = Files.createDirectories(root.resolve("scripts/sales reports"));
        var sql = Files.writeString(folder.resolve("demo.sql"), "SELECT 1");
        Files.writeString(root.resolve("scripts/other.sql"), "SELECT 2");
        var files = java.util.List.of(folder.toFile(), sql.toFile(), sql.toFile());
        assertEquals("@\"sales reports/\" @\"sales reports/demo.sql\"", SqlScripts.references(root, files));
        var context = new ToolExecutionContext(null, null, root, null, 10, 5);
        var list = new ListSqlFilesTool();
        assertEquals("sales reports/demo.sql", list.execute("{\"folder\":\"sales reports/\"}", context));
        assertThrows(SecurityException.class, () -> list.execute("{\"folder\":\"../\"}", context));
        assertThrows(SecurityException.class, () -> SqlScripts.references(root, java.util.List.of(root.toFile())));
        var other = Files.writeString(folder.resolve("private.txt"), "private");
        assertThrows(SecurityException.class, () -> SqlScripts.references(root, java.util.List.of(other.toFile())));
    }

    @Test
    void fileSnapshotAndProjectBoundary() throws Exception {
        var context = new ToolExecutionContext(null, null, root, null, 10, 5);
        assertThrows(SecurityException.class, () -> context.resolveSafeProjectPath("../outside.sql"));
        assertThrows(SecurityException.class, () -> context.resolveSafeProjectPath("project.db"));
        Path path = Files.createDirectory(root.resolve("scripts")).resolve("demo.sql");
        Files.writeString(path, "SELECT 1");
        assertEquals("demo.sql", new ListSqlFilesTool().execute("{}", context));
        var tool = new RunSqlFileTool();
        String prepared = tool.prepare("{\"path\":\"demo.sql\"}", context);
        Files.writeString(path, "DROP TABLE users");
        assertEquals("SELECT 1", tool.extractSqlPayload(prepared));
    }

    @Test
    void createsOnlyInsideScriptsAndNeverReplacesAnExistingScript() throws Exception {
        var context = new ToolExecutionContext(null, null, root, null, 10, 5);
        var create = ToolRegistry.createDefault().find("create_sql_file").orElseThrow();
        assertTrue(create.isWriteTool());
        String request = "{\"path\":\"reports/demo.sql\",\"content\":\"SELECT 1\"}";
        create.execute(request, context);
        assertEquals("SELECT 1", Files.readString(root.resolve("scripts/reports/demo.sql")));
        assertThrows(java.nio.file.FileAlreadyExistsException.class, () -> create.execute(request, context));
        Files.writeString(root.resolve("private.sql"), "outside");
        assertFalse(new ListSqlFilesTool().execute("{}", context).contains("private"));
        for (String name : java.util.List.of("../private.sql", "reports/../../private.sql", "..\\private.sql",
                "C:\\temp\\file.sql", "/absolute.sql", "demo.sql:other.sql", "NUL.sql", "file.txt")) {
            assertThrows(SecurityException.class, () -> context.resolveSafeProjectPath(name));
        }
        assertEquals("outside", Files.readString(root.resolve("private.sql")));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SQLAI_TEST_DB_PASSWORD", matches = ".+")
    void verifyDatabaseProviders() throws Exception {
        for (var provider : DatabaseRegistry.getAvailableProviders()) {
            int port = Integer.parseInt(System.getenv("SQLAI_TEST_" + provider.getId().toUpperCase() + "_PORT"));
            var config = new ConnectionConfig("127.0.0.1", port, "sqlai_db", "sqlai", true, System.getenv("SQLAI_TEST_DB_PASSWORD"));
            var context = new ToolExecutionContext(provider.getId(), config, root, null, 2, 5);
            String table = "agent_" + UUID.randomUUID().toString().replace("-", "");
            context.setCommitReview((sql, rows) -> true);
            SqlExecution.write(context, "CREATE TABLE " + table + " (id integer primary key)", false);
            try {
                String insert = "INSERT INTO " + table + " VALUES ";
                SqlExecution.write(context, insert + "(1);" + insert + "(2);", true);
                assertTrue(new ListTablesTool().execute("{}", context).contains(table));
                assertTrue(new DescribeTableTool().execute("{\"table\":\"" + table + "\"}", context).contains("id"));
                String select = "SELECT id FROM " + table;
                assertTrue(SqlExecution.read(context, select, false).contains("rows=2"));
                assertFalse(SqlExecution.read(context, select, true).isEmpty());
                assertThrows(java.sql.SQLException.class, () -> SqlExecution.read(context, "DELETE FROM " + table, false));
                assertThrows(java.sql.SQLException.class, () -> SqlExecution.write(context, insert + "(3);" + insert + "(1);", true));
                context.setCommitReview((sql, rows) -> false);
                assertTrue(SqlExecution.write(context, "DELETE FROM " + table, false).contains("rolled back"));
                assertTrue(SqlExecution.read(context, "SELECT COUNT(*) FROM " + table, false).contains("\n2\n"));
            } finally {
                context.setCommitReview((sql, rows) -> true);
                SqlExecution.write(context, "DROP TABLE " + table, false);
            }
        }
    }
}
