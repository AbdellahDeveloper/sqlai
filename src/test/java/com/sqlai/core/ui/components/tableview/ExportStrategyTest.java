package com.sqlai.core.ui.components.tableview;

import com.sqlai.core.ui.components.tableview.export.*;
import com.sqlai.core.ui.components.tableview.model.ColumnTypeCategory;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ExportStrategyTest {

    private final List<DataColumn> testColumns = List.of(
            new DataColumn(0, "ID", "INTEGER", ColumnTypeCategory.NUMBER, true, false, true),
            new DataColumn(1, "NAME", "VARCHAR", ColumnTypeCategory.TEXT, false, true, false)
    );

    private final List<DataRow> testRows = List.of(
            new DataRow(0, List.of(1, "Alice")),
            new DataRow(1, List.of(2, "Bob, with comma"))
    );

    @Test
    void testCsvExport() {
        DataExportStrategy strategy = ExportStrategyFactory.getStrategy(ExportFormat.CSV);
        String csv = strategy.export(testColumns, testRows, "users");

        assertTrue(csv.contains("ID,NAME"));
        assertTrue(csv.contains("1,Alice"));
        assertTrue(csv.contains("2,\"Bob, with comma\""));
    }

    @Test
    void testJsonExport() {
        DataExportStrategy strategy = ExportStrategyFactory.getStrategy(ExportFormat.JSON);
        String json = strategy.export(testColumns, testRows, "users");

        assertTrue(json.startsWith("[\n"));
        assertTrue(json.contains("\"ID\": 1"));
        assertTrue(json.contains("\"NAME\": \"Alice\""));
        assertTrue(json.endsWith("]\n"));
    }

    @Test
    void testSqlInsertExport() {
        DataExportStrategy strategy = ExportStrategyFactory.getStrategy(ExportFormat.SQL_INSERT);
        String sql = strategy.export(testColumns, testRows, "users");

        assertTrue(sql.contains("INSERT INTO users (ID, NAME) VALUES (1, 'Alice');"));
        assertTrue(sql.contains("INSERT INTO users (ID, NAME) VALUES (2, 'Bob, with comma');"));
    }

    @Test
    void testTsvExport() {
        DataExportStrategy strategy = ExportStrategyFactory.getStrategy(ExportFormat.TSV);
        String tsv = strategy.export(testColumns, testRows, "users");

        assertTrue(tsv.contains("ID\tNAME"));
        assertTrue(tsv.contains("1\tAlice"));
    }
}

