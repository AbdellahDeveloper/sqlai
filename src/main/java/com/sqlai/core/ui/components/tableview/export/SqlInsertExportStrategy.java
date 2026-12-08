package com.sqlai.core.ui.components.tableview.export;

import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;

import java.util.List;

public class SqlInsertExportStrategy implements DataExportStrategy {

    @Override
    public ExportFormat getFormat() {
        return ExportFormat.SQL_INSERT;
    }

    @Override
    public String export(List<DataColumn> columns, List<DataRow> rows, String tableName) {
        if (columns.isEmpty() || rows.isEmpty()) {
            return "";
        }
        String table = tableName != null && !tableName.isBlank() ? tableName : "table_data";
        StringBuilder sb = new StringBuilder();

        for (DataRow row : rows) {
            sb.append("INSERT INTO ").append(table).append(" (");
            for (int i = 0; i < columns.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(columns.get(i).getName());
            }
            sb.append(") VALUES (");
            for (int i = 0; i < columns.size(); i++) {
                if (i > 0) sb.append(", ");
                Object val = row.getValue(columns.get(i).getIndex());
                if (val == null) {
                    sb.append("NULL");
                } else if (val instanceof Number || val instanceof Boolean) {
                    sb.append(val);
                } else {
                    sb.append("'").append(val.toString().replace("'", "''")).append("'");
                }
            }
            sb.append(");\n");
        }
        return sb.toString();
    }
}

