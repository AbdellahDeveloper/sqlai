package com.sqlai.core.ui.components.tableview.export;

import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;

import java.util.List;

public class TsvExportStrategy implements DataExportStrategy {

    @Override
    public ExportFormat getFormat() {
        return ExportFormat.TSV;
    }

    @Override
    public String export(List<DataColumn> columns, List<DataRow> rows, String tableName) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) sb.append("\t");
            sb.append(columns.get(i).getName());
        }
        sb.append("\n");

        for (DataRow row : rows) {
            for (int i = 0; i < columns.size(); i++) {
                if (i > 0) sb.append("\t");
                Object val = row.getValue(columns.get(i).getIndex());
                sb.append(val != null ? val.toString().replace("\t", " ").replace("\n", " ") : "");
            }
            sb.append("\n");
        }
        return sb.toString();
    }
}

