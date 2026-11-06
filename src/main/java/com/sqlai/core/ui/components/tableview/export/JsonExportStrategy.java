package com.sqlai.core.ui.components.tableview.export;

import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;

import java.util.List;

public class JsonExportStrategy implements DataExportStrategy {

    @Override
    public ExportFormat getFormat() {
        return ExportFormat.JSON;
    }

    @Override
    public String export(List<DataColumn> columns, List<DataRow> rows, String tableName) {
        StringBuilder sb = new StringBuilder();
        sb.append("[\n");
        for (int r = 0; r < rows.size(); r++) {
            DataRow row = rows.get(r);
            sb.append("  {\n");
            for (int c = 0; c < columns.size(); c++) {
                DataColumn col = columns.get(c);
                Object val = row.getValue(col.getIndex());
                sb.append("    \"").append(escapeJson(col.getName())).append("\": ");
                if (val == null) {
                    sb.append("null");
                } else if (val instanceof Number || val instanceof Boolean) {
                    sb.append(val);
                } else {
                    sb.append("\"").append(escapeJson(val.toString())).append("\"");
                }
                if (c < columns.size() - 1) {
                    sb.append(",");
                }
                sb.append("\n");
            }
            sb.append("  }");
            if (r < rows.size() - 1) {
                sb.append(",");
            }
            sb.append("\n");
        }
        sb.append("]\n");
        return sb.toString();
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\b", "\\b")
                .replace("\f", "\\f")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}

