package com.sqlai.core.ui.components.tableview;

import com.sqlai.core.ui.components.tableview.model.ColumnTypeCategory;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DataColumnAndRowTest {

    @Test
    void testColumnTypeCategorization() {
        assertEquals(ColumnTypeCategory.NUMBER, ColumnTypeCategory.fromSqlType(java.sql.Types.INTEGER, "INT"));
        assertEquals(ColumnTypeCategory.NUMBER, ColumnTypeCategory.fromSqlType(java.sql.Types.BIGINT, "BIGINT"));
        assertEquals(ColumnTypeCategory.TEXT, ColumnTypeCategory.fromSqlType(java.sql.Types.VARCHAR, "VARCHAR"));
        assertEquals(ColumnTypeCategory.DATE_TIME, ColumnTypeCategory.fromSqlType(java.sql.Types.TIMESTAMP, "TIMESTAMP"));
        assertEquals(ColumnTypeCategory.BOOLEAN, ColumnTypeCategory.fromSqlType(java.sql.Types.BOOLEAN, "BOOLEAN"));
        assertEquals(ColumnTypeCategory.BINARY, ColumnTypeCategory.fromSqlType(java.sql.Types.BLOB, "BLOB"));
    }

    @Test
    void testDataColumnProperties() {
        DataColumn col = new DataColumn(0, "AGE", "INT", ColumnTypeCategory.NUMBER, true, false, true);
        assertEquals(0, col.getIndex());
        assertEquals("AGE", col.getName());
        assertEquals("INT", col.getTypeName());
        assertEquals(ColumnTypeCategory.NUMBER, col.getTypeCategory());
        assertTrue(col.isPrimaryKey());
        assertFalse(col.isNullable());
        assertTrue(col.isAutoIncrement());
        assertTrue(col.isVisible());

        col.setVisible(false);
        assertFalse(col.isVisible());
    }

    @Test
    void testDataRowDirtyTrackingAndRevert() {
        DataRow row = new DataRow(0, List.of("initial", 42));
        assertFalse(row.isDirty());
        assertFalse(row.isCellDirty(0));

        row.setValue(0, "updated");
        assertTrue(row.isDirty());
        assertTrue(row.isCellDirty(0));
        assertFalse(row.isCellDirty(1));

        row.revert();
        assertFalse(row.isDirty());
        assertEquals("initial", row.getValue(0));

        row.setValue(1, 99);
        assertTrue(row.isDirty());
        row.commit();
        assertFalse(row.isDirty());
        assertEquals(99, row.getValue(1));
    }
}

