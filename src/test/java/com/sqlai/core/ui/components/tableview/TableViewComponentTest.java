package com.sqlai.core.ui.components.tableview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.sqlai.core.ui.components.tableview.model.ColumnTypeCategory;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;
import com.sqlai.core.ui.components.tableview.presentation.GridPresentationStrategy;
import com.sqlai.core.ui.components.tableview.presentation.RecordPresentationStrategy;
import com.sqlai.core.ui.components.tableview.view.TableViewComponent;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

class TableViewComponentTest {

    @BeforeAll
    static void initJavaFX() {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException ignored) {
        }
    }

    @Test
    void testComponentInstantiationWithoutDuplicateChildren() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<TableViewComponent> componentRef = new AtomicReference<>();
        AtomicReference<Throwable> errorRef = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                TableViewComponent comp = new TableViewComponent(
                        "actor",
                        "sakila",
                        "generic",
                        () -> {
                            throw new SQLException("Mock connection");
                        });
                componentRef.set(comp);
            } catch (Throwable t) {
                errorRef.set(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errorRef.get());
        assertNotNull(componentRef.get());
        assertEquals("actor", componentRef.get().getTableName());
    }

    @Test
    void testRecordFieldEntryAndEditableValue() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean callbackInvoked = new AtomicBoolean(false);

        Platform.runLater(() -> {
            try {
                DataColumn col = new DataColumn(0, "FIRST_NAME", "VARCHAR", ColumnTypeCategory.TEXT, false, true,
                        false);
                DataRow row = new DataRow(0, List.of("ORIGINAL"));

                RecordPresentationStrategy strategy = new RecordPresentationStrategy();
                strategy.setCellEditCallback((r, colIdx) -> {
                    assertEquals(0, colIdx);
                    assertEquals("MODIFIED", r.getValue(0));
                    callbackInvoked.set(true);
                });

                RecordPresentationStrategy.RecordFieldEntry entry = new RecordPresentationStrategy.RecordFieldEntry(col,
                        row);

                assertEquals("FIRST_NAME", entry.columnName());
                assertEquals("VARCHAR", entry.typeName());
                assertEquals("ORIGINAL", entry.value());
                assertFalse(entry.isDirty());

                row.setValue(0, "MODIFIED");
                assertTrue(entry.isDirty());
                assertEquals("MODIFIED", entry.value());

                strategy.updateData(
                        new com.sqlai.core.ui.components.tableview.model.QueryResult(List.of(col), List.of(row), 1, 10,
                                20),
                        List.of(col));
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void testClearFilterVisibilityOnFilterApplied() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                TableViewComponent comp = new TableViewComponent(
                        "actor",
                        "sakila",
                        "generic",
                        () -> {
                            throw new SQLException("Mock connection");
                        });

                Button clearBtn = null;
                TextField filterField = null;
                for (javafx.scene.Node node : ((javafx.scene.layout.HBox) comp.getTop()).getChildren()) {
                    if (node instanceof Button b && b.getTooltip() != null
                            && "Clear Filter".equals(b.getTooltip().getText())) {
                        clearBtn = b;
                    } else if (node instanceof TextField tf) {
                        filterField = tf;
                    }
                }

                assertNotNull(clearBtn);
                assertNotNull(filterField);
                assertFalse(clearBtn.isVisible());
                assertFalse(clearBtn.isManaged());

                filterField.setText("actor_id > 10");
                filterField.fireEvent(new javafx.event.ActionEvent());

                assertTrue(clearBtn.isVisible());
                assertTrue(clearBtn.isManaged());

                clearBtn.fire();

                assertFalse(clearBtn.isVisible());
                assertFalse(clearBtn.isManaged());
                assertEquals("", filterField.getText());
            } catch (Throwable t) {
                fail(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void testTopBarActionButtonsVisibility() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                TableViewComponent comp = new TableViewComponent(
                        "actor",
                        "sakila",
                        "generic",
                        () -> {
                            throw new SQLException("Mock connection");
                        });

                Button saveBtn = null;
                Button cancelBtn = null;
                Button refreshBtn = null;
                Button columnsBtn = null;

                for (javafx.scene.Node node : ((javafx.scene.layout.HBox) comp.getTop()).getChildren()) {
                    if (node instanceof Button b) {
                        if ("Save".equals(b.getText()))
                            saveBtn = b;
                        else if ("Cancel".equals(b.getText()))
                            cancelBtn = b;
                        else if (b.getTooltip() != null && "Refresh".equals(b.getTooltip().getText()))
                            refreshBtn = b;
                        else if (b.getTooltip() != null && "Configure Columns".equals(b.getTooltip().getText()))
                            columnsBtn = b;
                    }
                }

                assertNotNull(refreshBtn);
                assertNotNull(saveBtn);
                assertNotNull(cancelBtn);
                assertNotNull(columnsBtn);

                assertTrue(refreshBtn.isVisible());
                assertTrue(refreshBtn.isManaged());
                assertTrue(columnsBtn.isVisible());
                assertTrue(columnsBtn.isManaged());

                assertFalse(saveBtn.isVisible());
                assertFalse(saveBtn.isManaged());
                assertFalse(cancelBtn.isVisible());
                assertFalse(cancelBtn.isManaged());
            } catch (Throwable t) {
                fail(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void testPaginationButtonsDisabledOnSinglePageOrNoData() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                TableViewComponent comp = new TableViewComponent(
                        "actor",
                        "sakila",
                        "generic",
                        () -> {
                            throw new SQLException("Mock connection");
                        });

                javafx.scene.layout.VBox bottom = (javafx.scene.layout.VBox) comp.getBottom();
                javafx.scene.layout.HBox actionsBar = (javafx.scene.layout.HBox) bottom.getChildren().get(0);

                Button firstBtn = null;
                Button prevBtn = null;
                Button nextBtn = null;
                Button lastBtn = null;

                for (javafx.scene.Node n : actionsBar.getChildren()) {
                    if (n instanceof Button b && b.getGraphic() instanceof org.kordamp.ikonli.javafx.FontIcon fi) {
                        String icon = fi.getIconLiteral();
                        if ("fas-step-backward".equals(icon))
                            firstBtn = b;
                        else if ("fas-chevron-left".equals(icon))
                            prevBtn = b;
                        else if ("fas-chevron-right".equals(icon))
                            nextBtn = b;
                        else if ("fas-step-forward".equals(icon))
                            lastBtn = b;
                    }
                }

                assertNotNull(firstBtn);
                assertNotNull(prevBtn);
                assertNotNull(nextBtn);
                assertNotNull(lastBtn);

                assertTrue(firstBtn.isDisable());
                assertTrue(prevBtn.isDisable());
                assertTrue(nextBtn.isDisable());
                assertTrue(lastBtn.isDisable());
            } catch (Throwable t) {
                fail(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void testRecordFieldEntryConstructors() {
        RecordPresentationStrategy.RecordFieldEntry entry1 = new RecordPresentationStrategy.RecordFieldEntry("id",
                "INTEGER", "100");
        assertEquals("id", entry1.name());
        assertEquals("id", entry1.columnName());
        assertEquals("INTEGER", entry1.type());
        assertEquals("INTEGER", entry1.typeName());
        assertEquals("100", entry1.value());

        RecordPresentationStrategy.RecordFieldEntry entry2 = new RecordPresentationStrategy.RecordFieldEntry("name",
                "VARCHAR", (Object) "Alice");
        assertEquals("Alice", entry2.value());

        DataColumn col = new DataColumn(0, "email", "VARCHAR", ColumnTypeCategory.TEXT, false, true, false);
        DataRow row = new DataRow(0, List.of("test@example.com"));
        RecordPresentationStrategy.RecordFieldEntry entry3 = new RecordPresentationStrategy.RecordFieldEntry(col, row);
        assertEquals("email", entry3.columnName());
        assertEquals("VARCHAR", entry3.typeName());
        assertEquals("test@example.com", entry3.value());
        assertFalse(entry3.isDirty());
    }

    @Test
    void testGridRowContextMenu() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                GridPresentationStrategy grid = new GridPresentationStrategy();
                TableView<DataRow> tv = grid.getTableView();
                assertNotNull(tv.getRowFactory());

                TableRow<DataRow> tableRow = tv.getRowFactory().call(tv);
                assertNotNull(tableRow);

                boolean[] added = new boolean[1];
                boolean[] duplicated = new boolean[1];
                boolean[] deleted = new boolean[1];
                grid.setAddRowCallback(() -> added[0] = true);
                grid.setDuplicateRowCallback(() -> duplicated[0] = true);
                grid.setDeleteRowCallback(() -> deleted[0] = true);

                ContextMenu emptyMenu = tableRow.getContextMenu();
                assertNotNull(emptyMenu);
                assertEquals(1, emptyMenu.getItems().size());
                MenuItem addItem = emptyMenu.getItems().get(0);
                assertEquals("Add Row", addItem.getText());
                addItem.fire();
                assertTrue(added[0]);

                ContextMenu rowMenu = grid.createRowContextMenu();
                assertEquals(2, rowMenu.getItems().size());
                MenuItem dupItem = rowMenu.getItems().get(0);
                MenuItem delItem = rowMenu.getItems().get(1);
                assertEquals("Duplicate", dupItem.getText());
                assertEquals("Delete", delItem.getText());

                dupItem.fire();
                assertTrue(duplicated[0]);

                delItem.fire();
                assertTrue(deleted[0]);
            } catch (Throwable t) {
                fail(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }
}
