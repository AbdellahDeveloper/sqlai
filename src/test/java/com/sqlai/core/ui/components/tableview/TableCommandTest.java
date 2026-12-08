package com.sqlai.core.ui.components.tableview;

import com.sqlai.core.ui.components.tableview.command.*;
import com.sqlai.core.ui.components.tableview.dialect.MySqlDialectStrategy;
import com.sqlai.core.ui.components.tableview.model.ColumnTypeCategory;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TableCommandTest {

    @Test
    void testCommandManagerDirtyStateAndRollback() {
        TableCommandManager manager = new TableCommandManager();
        assertFalse(manager.isDirty());

        List<DataColumn> cols = List.of(new DataColumn(0, "val", "VARCHAR", ColumnTypeCategory.TEXT, false, true, false));
        DataRow row = new DataRow(0, List.of("oldVal"));
        List<DataRow> list = new ArrayList<>(List.of(row));

        row.setValue(0, "newVal");
        UpdateCellCommand cmd = new UpdateCellCommand("tbl", null, new MySqlDialectStrategy(), row, cols.get(0), cols, "oldVal", "newVal");

        manager.addCommand(cmd);
        assertTrue(manager.isDirty());
        assertEquals("newVal", row.getValue(0));

        manager.rollbackAll();
        assertFalse(manager.isDirty());
        assertEquals("oldVal", row.getValue(0));
    }

    @Test
    void testInsertAndUndo() {
        TableCommandManager manager = new TableCommandManager();
        List<DataColumn> cols = List.of(new DataColumn(0, "val", "VARCHAR", ColumnTypeCategory.TEXT, false, true, false));
        List<DataRow> list = new ArrayList<>();

        DataRow newRow = DataRow.createNewRow(0, 1);
        list.add(newRow);

        InsertRowCommand cmd = new InsertRowCommand("tbl", null, new MySqlDialectStrategy(), newRow, cols, list);
        manager.addCommand(cmd);
        assertEquals(1, list.size());

        manager.rollbackAll();
        assertEquals(0, list.size());
    }

    @Test
    void testDeleteAndUndo() {
        TableCommandManager manager = new TableCommandManager();
        List<DataColumn> cols = List.of(new DataColumn(0, "val", "VARCHAR", ColumnTypeCategory.TEXT, false, true, false));
        DataRow row = new DataRow(0, List.of("data"));
        List<DataRow> list = new ArrayList<>(List.of(row));

        list.remove(row);
        DeleteRowCommand cmd = new DeleteRowCommand("tbl", null, new MySqlDialectStrategy(), row, cols, list);
        manager.addCommand(cmd);
        assertEquals(0, list.size());

        manager.rollbackAll();
        assertEquals(1, list.size());
    }
}

