package com.sqlai.core.ui.components.tableview.export;

import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;

import java.util.List;

public class CsvExportStrategy implements DataExportStrategy {

    @Override
    public ExportFormat getFormat() {
        return ExportFormat.CSV;
    }

    @Override
    public String export(List<DataColumn> columns, List<DataRow> rows, String tableName) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(escapeCsv(columns.get(i).getName()));
        }
        sb.append("\n");

        for (DataRow row : rows) {
            for (int i = 0; i < columns.size(); i++) {
                if (i > 0) sb.append(",");
                Object val = row.getValue(columns.get(i).getIndex());
                sb.append(val != null ? escapeCsv(val.toString()) : "");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}

