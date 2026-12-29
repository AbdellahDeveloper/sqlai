package com.sqlai.harness.tools;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ScriptReviewTest {
    @TempDir Path project;

    @Test
    void refusesLinkedScriptFolders() throws IOException {
        Path scripts = Files.createDirectories(project.resolve("scripts"));
        Path outside = Files.createDirectory(project.resolve("outside"));
        try {
            Files.createSymbolicLink(scripts.resolve("linked"), outside);
        } catch (UnsupportedOperationException | java.nio.file.FileSystemException e) {
            org.junit.jupiter.api.Assumptions.abort("Cannot create symbolic links on this runner: " + e.getMessage());
        }
        var review = new ScriptReview(project, () -> {});
        assertThrows(SecurityException.class, () -> review.stage("linked/new.sql", "SELECT 1", true));
        assertTrue(review.changes().isEmpty());
        assertFalse(Files.exists(outside.resolve("new.sql")));
    }

    @Test
    void updateFileEditsOnlyUniqueBlocksInActMode() throws Exception {
        var registry = ToolRegistry.createDefault();
        var tool = registry.find("update_file").orElseThrow();
        assertTrue(tool.mayOverwriteFile());
        for (var mode : com.sqlai.harness.policy.AgentMode.values()) {
            assertEquals(mode == com.sqlai.harness.policy.AgentMode.ACT,
                    registry.specificationsForMode(mode).stream().anyMatch(spec -> spec.name().equals(tool.name())));
        }
        var context = new ToolExecutionContext(null, null, project, null, 10, 5);
        var file = Files.createDirectories(project.resolve("scripts")).resolve("query.sql");
        String request = """
                {"path":"query.sql","old_text":"SELECT 1;\\nSELECT 2;","new_text":"SELECT 3;\\nSELECT 4;"}
                """;
        assertTrue(tool.execute(request, context).startsWith("Error:"));
        assertFalse(Files.exists(file));
        Files.writeString(file, "BEGIN;\r\nSELECT 1;\r\nSELECT 2;\r\nCOMMIT;");
        assertThrows(SecurityException.class, () -> tool.execute(request.replace("query.sql", "../query.sql"), context));
        assertTrue(tool.execute(request.replace(" 1;\\nSELECT 2;", ""), context).startsWith("Error:"));
        tool.execute(request, context);
        assertEquals("BEGIN;\r\nSELECT 3;\r\nSELECT 4;\r\nCOMMIT;", Files.readString(file));
    }

    @Test
    void updateFileUsesPendingTextAndRetainsOriginalForReview() throws Exception {
        var review = new ScriptReview(project, () -> {});
        var context = new ToolExecutionContext(null, null, project, null, 10, 5) {
            @Override
            ScriptReview review() {
                return review;
            }
        };
        var file = Files.createDirectories(project.resolve("scripts")).resolve("query.sql");
        Files.writeString(file, "SELECT 1;");
        review.stage("query.sql", "SELECT 2;", false);
        var tool = new UpdateProjectFileTool();
        String request = """
                {"path":"query.sql","old_text":"2","new_text":"3"}
                """;
        tool.execute(request, context);
        assertTrue(tool.execute(request, context).startsWith("Error:"));
        assertEquals("SELECT 1;", Files.readString(file));
        assertEquals("SELECT 1;", review.find(file).original());
        assertEquals("SELECT 3;", review.find(file).proposed());
        review.resolve(review.find(file), true);
        assertEquals("SELECT 3;", Files.readString(file));
    }

    @Test
    void stagesAndResolvesDistinctFilesWithoutChangingOriginals() throws Exception {
        var review = new ScriptReview(project, () -> {});
        var existing = Files.createDirectories(project.resolve("scripts")).resolve("query.sql");
        Files.writeString(existing, "SELECT 1");
        review.stage("query.sql", "SELECT 2", false);
        var old = review.find(existing);
        review.stage("query.sql", "SELECT 3", false);
        review.stage("sub/new.sql", "SELECT 4", true);
        assertThrows(IOException.class, () -> review.stage("sub/new.sql", "", true));
        assertThrows(IOException.class, () -> review.resolve(old, true));
        assertThrows(SecurityException.class, () -> review.stage("../hidden.sql", "", true));
        assertEquals(2, review.changes().size());
        assertEquals("SELECT 1", review.find(existing).original());
        assertEquals("SELECT 1", Files.readString(existing));
        var created = review.changes().getLast();
        assertFalse(Files.exists(created.path()));
        review.resolve(created, true);
        assertEquals("SELECT 4", Files.readString(created.path()));
        review.resolve(review.find(existing), false);
        assertEquals("SELECT 1", Files.readString(existing));
        assertTrue(review.changes().isEmpty());
    }

    @Test
    void bulkReviewPreservesExternalEdits() throws Exception {
        var review = new ScriptReview(project, () -> {});
        var path = Files.createDirectories(project.resolve("scripts")).resolve("query.sql");
        Files.writeString(path, "original");
        review.stage("query.sql", "accepted", false);
        review.resolve(review.find(path), true);
        assertEquals("accepted", Files.readString(path));
        review.stage("query.sql", "conflict", false);
        review.stage("new.sql", "discard", true);
        Files.writeString(path, "external");
        assertThrows(IOException.class, () -> review.resolve(review.find(path), true));
        for (var change : review.changes()) {
            review.resolve(change, false);
        }
        assertEquals("external", Files.readString(path));
        assertFalse(Files.exists(project.resolve("scripts/new.sql")));
    }

    @Test
    void usesLiveCatalogWhenConfigurationIsBlank() throws Exception {
        var context = new ToolExecutionContext("mysql", new com.sqlai.core.db.dto.ConnectionConfig("jdbc:mysql://localhost/books"),
                project, null, 10, 5);
        var connection = (java.sql.Connection) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{java.sql.Connection.class}, (proxy, method, args) -> "books");
        assertEquals("books", context.catalog(connection));
        context.selectDatabase("library");
        assertEquals("library", context.catalog(connection));
    }
}
