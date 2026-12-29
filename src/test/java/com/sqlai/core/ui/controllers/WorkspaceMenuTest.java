package com.sqlai.core.ui.controllers;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import com.sqlai.core.ui.components.sidebar.DatabaseTreeNode;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.control.Menu;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.BorderPane;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkspaceMenuTest {
    @org.junit.jupiter.api.BeforeAll
    static void start() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
        }
    }

    private static KeyEvent shortcut(KeyCode code, boolean shift) {
        boolean mac = System.getProperty("os.name").startsWith("Mac");
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, !mac, false, mac);
    }

    @Test
    void zoomWorksWithNoOpenScript() throws Exception {
        var task = new FutureTask<Void>(() -> {
            var loader = new FXMLLoader(getClass().getResource("/fxml/workspace-view.fxml"));
            BorderPane root = loader.load();
            try (WorkspaceController workspace = loader.getController()) {
                new javafx.scene.Scene(root, 1100, 700);
                root.applyCss();
                var status = (javafx.scene.control.Label) root.getBottom();
                var view = (Menu) loader.getNamespace().get("viewMenu");
                var actions = view.getItems().stream().collect(java.util.stream.Collectors.toMap(
                        javafx.scene.control.MenuItem::getText, item -> item));
                root.layout();
                var bar = (MenuBar) root.getTop();
                var labels = bar.lookupAll(".label").stream().map(javafx.scene.control.Label.class::cast).toList();
                assertEquals(bar.getMenus().size(), labels.size());
                double initialFont = labels.getFirst().getFont().getSize();
                double initialHeight = bar.getHeight();
                double initial = status.getFont().getSize();
                actions.get("Zoom In").fire();
                assertTrue(status.getFont().getSize() > initial);
                assertTrue(status.getText().contains("110% zoom"));
                actions.get("Zoom Out").fire();
                assertEquals(initial, status.getFont().getSize());
                root.fireEvent(shortcut(KeyCode.EQUALS, true));
                root.fireEvent(shortcut(KeyCode.ADD, false));
                assertTrue(status.getText().contains("120% zoom"));
                root.fireEvent(shortcut(KeyCode.SUBTRACT, false));
                assertTrue(status.getText().contains("110% zoom"));
                root.fireEvent(shortcut(KeyCode.DIGIT0, false));
                assertEquals(initial, status.getFont().getSize());
                assertTrue(actions.get("Reset Zoom").isDisable());
                for (var label : labels) assertEquals(initialFont, label.getFont().getSize(), label.getText());
                for (int i = 0; i < 10; i++) actions.get("Zoom In").fire();
                root.layout();
                assertTrue(bar.getHeight() > initialHeight);
                for (var label : labels) assertTrue(label.getFont().getSize() > initialFont);
                actions.get("Reset Zoom").fire();
                root.layout();
                for (var label : labels) assertEquals(initialFont, label.getFont().getSize(), label.getText());
                assertEquals(initialHeight, bar.getHeight());
            }
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }

    @Test
    void loadsMenusWithWorkspacePanels() throws Exception {
        var task = new FutureTask<Void>(() -> {
            var loader = new FXMLLoader(getClass().getResource("/fxml/workspace-view.fxml"));
            BorderPane root = loader.load();
            try (WorkspaceController workspace = loader.getController()) {
                var menus = ((MenuBar) root.getTop()).getMenus();
                assertEquals(List.of("File", "Edit", "View", "Query", "Database", "AI", "Help"),
                        menus.stream().map(Menu::getText).toList());
                assertNotNull(loader.getNamespace().get("agentViewController"));
                assertNotNull(loader.getNamespace().get("logTab"));
                var terminal = (javafx.scene.layout.AnchorPane) loader.getNamespace().get("terminalPane");
                var manager = (javafx.scene.control.SplitPane) terminal.getChildren().getFirst();
                var host = (javafx.scene.layout.StackPane) manager.getItems().getFirst();
                assertEquals(1, host.getChildren().size(), "An unshown workspace should only have the empty terminal view");
                assertEquals(List.of("About"), menus.getLast().getItems().stream()
                        .map(javafx.scene.control.MenuItem::getText).toList());
                var items = menus.stream().flatMap(m -> m.getItems().stream()).toList();
                var keys = new java.util.HashSet<javafx.scene.input.KeyCombination>();
                for (var item : items) {
                    if (item.getAccelerator() != null) assertTrue(keys.add(item.getAccelerator()), item.getText());
                }
                assertTrue(items.stream().filter(item -> List.of("Commit Transaction", "Rollback Transaction",
                        "Execute Script", "Stop Query", "Save SQL Script", "Explain Execution Plan").contains(item.getText()))
                        .allMatch(javafx.scene.control.MenuItem::isDisable));
                var toggle = (javafx.scene.control.CheckMenuItem) loader.getNamespace().get("navigatorTabMenuItem");
                toggle.setSelected(false);
                items.stream().filter(item -> "Reset Layout".equals(item.getText())).findFirst().orElseThrow().fire();
                assertTrue(toggle.isSelected());
                assertNotNull(((javafx.scene.control.Tab) loader.getNamespace().get("navigatorTab")).getTabPane());
            }
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }

    @Test
    void monacoCommandsEditSelectionAndKeepUndo() throws Exception {
        var check = new java.util.concurrent.CompletableFuture<Void>();
        Platform.runLater(() -> {
            try {
                var editor = new eu.mihosoft.monacofx.MonacoFX();
                var tabs = new javafx.scene.control.TabPane(new javafx.scene.control.Tab("test", editor));
                new javafx.scene.Scene(tabs, 800, 500);
                tabs.applyCss();
                tabs.layout();
                var actions = new EditorActions(tabs);
                var menu = new Menu("Edit");
                var commands = new WorkspaceCommands();
                actions.install(commands, menu, com.sqlai.core.db.provider.MySqlProvider::new);
                actions.register(editor, () -> {
                    try {
                        commands.refresh();
                        assertTrue(actions.ready());
                        var engine = editor.getWebEngine();
                        String font = "editorView.getOption(monaco.editor.EditorOption.fontSize)";
                        int initial = ((Number) engine.executeScript(font)).intValue();
                        actions.setZoom(120);
                        assertTrue(((Number) engine.executeScript(font)).intValue() > initial);
                        actions.setZoom(80);
                        assertTrue(((Number) engine.executeScript(font)).intValue() < initial);
                        actions.setZoom(100);
                        assertEquals(initial, ((Number) engine.executeScript(font)).intValue());
                        actions.replace("select 'value' from books where id=1", true);
                        assertEquals("select 'value' from books where id=1", actions.document());
                        editor.getWebEngine().executeScript("editorView.setSelection(new monaco.Range(1,1,1,7))");
                        assertEquals("select", actions.selection());
                        actions.replace("SELECT", false);
                        assertTrue(actions.document().startsWith("SELECT 'value'"));
                        menu.getItems().stream().filter(i -> "Undo".equals(i.getText())).findFirst().orElseThrow().fire();
                        assertTrue(actions.document().startsWith("select 'value'"));
                        editor.getWebEngine().executeScript("editorView.setPosition({lineNumber:1,column:1})");
                        var keys = shortcut(KeyCode.F, true);
                        assertTrue(commands.dispatch(keys));
                        assertTrue(keys.isConsumed());
                        assertTrue(actions.document().contains("\n"));
                        assertTrue(actions.document().contains("'value'"));
                        check.complete(null);
                    } catch (Throwable error) {
                        check.completeExceptionally(error);
                    }
                });
            } catch (Throwable error) {
                check.completeExceptionally(error);
            }
        });
        check.get(25, TimeUnit.SECONDS);
    }

    @Test
    void editorSessionLimitsResultsAndTracksManualTransactions() throws Exception {
        var complete = new java.util.concurrent.CompletableFuture<Void>();
        Platform.runLater(() -> {
            var provider = new com.sqlai.core.db.provider.MySqlProvider() {
                @Override
                public java.sql.Connection createScriptConnection(com.sqlai.core.db.dto.ConnectionConfig config)
                        throws java.sql.SQLException {
                    return java.sql.DriverManager.getConnection("jdbc:sqlite::memory:");
                }
            };
            var config = new com.sqlai.core.db.dto.ConnectionConfig("jdbc:sqlite::memory:");
            var step = new java.util.concurrent.atomic.AtomicInteger();
            var result = new java.util.concurrent.atomic.AtomicReference<com.sqlai.core.ui.components.tableview.model.QueryResult>();
            var current = new java.util.concurrent.atomic.AtomicReference<WorkspaceSession>();
            var session = new WorkspaceSession(() -> {
                WorkspaceSession active = current.get();
                if (!active.idle()) return;
                try {
                    switch (step.getAndIncrement()) {
                        case 0 -> active.autoCommit(false);
                        case 1 -> active.execute(provider, config, "", "SELECT 1 UNION ALL SELECT 2", false,
                                result::set, message -> complete.completeExceptionally(new AssertionError(message)));
                        case 2 -> {
                            assertEquals(1, result.get().rows().size());
                            assertTrue(active.history.available());
                            assertTrue(active.pending());
                            active.finish(false, () -> {});
                        }
                        case 3 -> {
                            assertFalse(active.pending());
                            assertFalse(active.canStop());
                            active.close();
                            complete.complete(null);
                        }
                    }
                } catch (Throwable failure) {
                    active.close();
                    complete.completeExceptionally(failure);
                }
            });
            current.set(session);
            session.limit(1);
        });
        complete.get(15, TimeUnit.SECONDS);
    }

    @Test
    @SuppressWarnings("unchecked")
    void explorerRowsScaleTogether(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var task = new FutureTask<Void>(() -> {
            var loader = new FXMLLoader(getClass().getResource("/fxml/sidebar/sidebar-view.fxml"));
            javafx.scene.layout.VBox root = loader.load();
            var controller = (com.sqlai.core.ui.components.sidebar.SidebarController) loader.getController();
            try {
                new javafx.scene.Scene(root, 360, 600);
                var db = (TreeView<DatabaseTreeNode>) loader.getNamespace().get("dbTreeView");
                var folder = new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLES_FOLDER, "Tables (2)"));
                folder.getChildren().add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, "books")));
                folder.getChildren().add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, "comments")));
                folder.setExpanded(true);
                db.setRoot(new TreeItem<>());
                db.getRoot().getChildren().add(folder);
                db.getRoot().setExpanded(true);
                var files = (TreeView<java.io.File>) loader.getNamespace().get("scriptTreeView");
                files.setRoot(new TreeItem<>(dir.toFile()));
                var scripts = new TreeItem<>(java.nio.file.Files.createDirectory(dir.resolve("seeds")).toFile());
                scripts.getChildren().add(new TreeItem<>(dir.resolve("books.sql").toFile()));
                scripts.setExpanded(true);
                files.getRoot().getChildren().add(scripts);
                files.getRoot().setExpanded(true);
                for (int size : List.of(13, 26, 9, 13)) {
                    root.setStyle("-fx-font-size: " + size + "px;");
                    root.applyCss();
                    root.layout();
                    for (var tree : List.of(db, files)) {
                        var cell = tree.lookupAll(".tree-cell").stream().map(TreeCell.class::cast)
                                .filter(row -> row.getIndex() == 0).findFirst().orElseThrow();
                        var label = (javafx.scene.control.Label) cell.getGraphic().lookup(".label");
                        assertEquals(size, label.getFont().getSize(), 0.5);
                        assertEquals(size * 1.85, cell.getHeight(), 1);
                        assertTrue(label.getHeight() <= cell.getHeight());
                        var icon = (org.kordamp.ikonli.javafx.FontIcon) ((javafx.scene.layout.HBox) cell.getGraphic()).getChildren().getFirst();
                        assertEquals(size, icon.getIconSize(), 1);
                    }
                }
            } finally {
                controller.shutdown();
            }
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }
}
