package com.sqlai.core.ui.components.sidebar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.sqlai.core.db.model.ForeignKey;
import com.sqlai.core.db.provider.PostgreSqlProvider;

import javafx.application.Platform;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;

class DatabaseTreeNodeTest {

        @BeforeAll
        static void initJavaFX() {
                try {
                        Platform.startup(() -> {
                        });
                } catch (IllegalStateException ignored) {
                }
        }

        @Test
        void testNodeCreation() {
                DatabaseTreeNode node = DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, "users", "TABLE", null);
                assertEquals(DatabaseTreeNode.NodeType.TABLE, node.type());
                assertEquals("users", node.name());
                assertEquals("TABLE", node.subtitle());
                assertNull(node.payload());
        }

        @Test
        void testFactoryMethods() {
                DatabaseTreeNode node = DatabaseTreeNode.of(DatabaseTreeNode.NodeType.DATABASE, "main_db");
                assertEquals(DatabaseTreeNode.NodeType.DATABASE, node.type());
                assertEquals("main_db", node.name());
                assertNull(node.subtitle());

                DatabaseTreeNode colNode = DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMN_PK, "id", "BIGINT");
                assertEquals(DatabaseTreeNode.NodeType.COLUMN_PK, colNode.type());
                assertEquals("id", colNode.name());
                assertEquals("BIGINT", colNode.subtitle());
        }

        @Test
        void testLazyDatabaseTreeItemEnsureLoaded() {
                LazyDatabaseTreeItem item = new LazyDatabaseTreeItem(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLES_FOLDER, "Tables"),
                                null,
                                () -> List.of(new TreeItem<>(
                                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, "orders"))));

                assertFalse(item.isLoaded());
                item.ensureLoaded();
                assertTrue(item.isLoaded());
                assertEquals(1, item.getChildren().size());
                assertEquals("orders", item.getChildren().get(0).getValue().name());

                item.ensureLoaded();
                assertEquals(1, item.getChildren().size());
        }

        @Test
        void testDatabaseTreeCellForeignKeyContextMenu() {
                AtomicReference<String> navigatedTable = new AtomicReference<>();
                AtomicReference<String> navigatedColumn = new AtomicReference<>();

                DatabaseTreeCell cell = new DatabaseTreeCell((tbl, col) -> {
                        navigatedTable.set(tbl);
                        navigatedColumn.set(col);
                });

                TreeItem<DatabaseTreeNode> tableItem = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, "orders"));
                TreeItem<DatabaseTreeNode> fksFolder = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.FKS_FOLDER, "Foreign Keys"));
                ForeignKey fk = new ForeignKey("fk_orders_customer", "customer_id", "customers", "id");
                TreeItem<DatabaseTreeNode> fkItem = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.FOREIGN_KEY, fk.name(),
                                                "customer_id -> customers(id)",
                                                fk));

                tableItem.getChildren().add(fksFolder);
                fksFolder.getChildren().add(fkItem);

                TreeView<DatabaseTreeNode> treeView = new TreeView<>(tableItem);
                cell.updateTreeView(treeView);
                cell.updateTreeItem(fkItem);
                cell.updateItem(fkItem.getValue(), false);

                ContextMenu menu = cell.getContextMenu();
                assertNotNull(menu);

                MenuItem goToReferenced = menu.getItems().stream()
                                .filter(m -> m.getText() != null && m.getText().contains("customers.id"))
                                .findFirst()
                                .orElse(null);
                assertNotNull(goToReferenced);
                goToReferenced.getOnAction().handle(null);
                assertEquals("customers", navigatedTable.get());
                assertEquals("id", navigatedColumn.get());

                MenuItem goToSource = menu.getItems().stream()
                                .filter(m -> m.getText() != null && m.getText().contains("customer_id"))
                                .findFirst()
                                .orElse(null);
                assertNotNull(goToSource);
                goToSource.getOnAction().handle(null);
                assertEquals("orders", navigatedTable.get());
                assertEquals("customer_id", navigatedColumn.get());
        }

        @Test
        void testInboundForeignKeyContextMenu() {
                AtomicReference<String> navigatedTable = new AtomicReference<>();
                AtomicReference<String> navigatedColumn = new AtomicReference<>();

                DatabaseTreeCell cell = new DatabaseTreeCell((tbl, col) -> {
                        navigatedTable.set(tbl);
                        navigatedColumn.set(col);
                });

                TreeItem<DatabaseTreeNode> tableItem = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, "customers"));
                TreeItem<DatabaseTreeNode> refsFolder = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.REFERENCES_FOLDER, "References (1)"));
                ForeignKey inboundFk = new ForeignKey("fk_orders_customer", "customer_id", "orders", "id");
                TreeItem<DatabaseTreeNode> refItem = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.INBOUND_FOREIGN_KEY, inboundFk.name(),
                                                "orders(customer_id) -> id", inboundFk));

                tableItem.getChildren().add(refsFolder);
                refsFolder.getChildren().add(refItem);

                TreeView<DatabaseTreeNode> treeView = new TreeView<>(tableItem);
                cell.updateTreeView(treeView);
                cell.updateTreeItem(refItem);
                cell.updateItem(refItem.getValue(), false);

                ContextMenu menu = cell.getContextMenu();
                assertNotNull(menu);

                MenuItem goToReferencing = menu.getItems().stream()
                                .filter(m -> m.getText() != null && m.getText().contains("orders.customer_id"))
                                .findFirst()
                                .orElse(null);
                assertNotNull(goToReferencing);
                goToReferencing.getOnAction().handle(null);
                assertEquals("orders", navigatedTable.get());
                assertEquals("customer_id", navigatedColumn.get());
        }

        @Test
        void testColumnFkContextMenu() {
                AtomicReference<String> navigatedTable = new AtomicReference<>();
                AtomicReference<String> navigatedColumn = new AtomicReference<>();

                DatabaseTreeCell cell = new DatabaseTreeCell((tbl, col) -> {
                        navigatedTable.set(tbl);
                        navigatedColumn.set(col);
                });

                TreeItem<DatabaseTreeNode> tableItem = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, "orders"));
                TreeItem<DatabaseTreeNode> colsFolder = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMNS_FOLDER, "Columns (1)"));
                ForeignKey fk = new ForeignKey("fk_orders_customer", "customer_id", "customers", "id");
                TreeItem<DatabaseTreeNode> colItem = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMN_FK, "customer_id",
                                                "BIGINT [FK -> customers.id]", fk));

                tableItem.getChildren().add(colsFolder);
                colsFolder.getChildren().add(colItem);

                TreeView<DatabaseTreeNode> treeView = new TreeView<>(tableItem);
                cell.updateTreeView(treeView);
                cell.updateTreeItem(colItem);
                cell.updateItem(colItem.getValue(), false);

                ContextMenu menu = cell.getContextMenu();
                assertNotNull(menu);

                MenuItem goToRef = menu.getItems().stream()
                                .filter(m -> m.getText() != null && m.getText().contains("customers.id"))
                                .findFirst()
                                .orElse(null);
                assertNotNull(goToRef);
                goToRef.getOnAction().handle(null);
                assertEquals("customers", navigatedTable.get());
                assertEquals("id", navigatedColumn.get());
        }

        @Test
        void testColumnQualifiedNameInSchema() {
                DatabaseTreeCell cell = new DatabaseTreeCell(null);

                TreeItem<DatabaseTreeNode> schemaItem = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.SCHEMA, "public"));
                TreeItem<DatabaseTreeNode> tableItem = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.TABLE, "users"));
                TreeItem<DatabaseTreeNode> colsFolder = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMNS_FOLDER, "Columns (1)"));
                TreeItem<DatabaseTreeNode> colItem = new TreeItem<>(
                                DatabaseTreeNode.of(DatabaseTreeNode.NodeType.COLUMN_PK, "id", "BIGINT"));

                schemaItem.getChildren().add(tableItem);
                tableItem.getChildren().add(colsFolder);
                colsFolder.getChildren().add(colItem);

                TreeView<DatabaseTreeNode> treeView = new TreeView<>(schemaItem);
                cell.updateTreeView(treeView);
                cell.updateTreeItem(colItem);
                cell.updateItem(colItem.getValue(), false);

                ContextMenu menu = cell.getContextMenu();
                assertNotNull(menu);

                MenuItem copyQual = menu.getItems().stream()
                                .filter(m -> m.getText() != null && m.getText().contains("Copy Qualified Name"))
                                .findFirst()
                                .orElse(null);
                assertNotNull(copyQual);

                boolean hasCopyColumnName = menu.getItems().stream()
                                .anyMatch(m -> "Copy Column Name".equals(m.getText()));
                assertTrue(hasCopyColumnName);

                boolean hasGenericCopyName = menu.getItems().stream()
                                .anyMatch(m -> "Copy Name".equals(m.getText()));
                assertFalse(hasGenericCopyName);
        }

        @Test
        void testPostgreSqlProviderSupportsSchemas() {
                PostgreSqlProvider provider = new PostgreSqlProvider();
                assertTrue(provider.supportsSchemas());
        }
}