package com.sqlai.core.ui.components.tableview.export;

import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;

import java.util.List;

public interface DataExportStrategy {

    ExportFormat getFormat();

    String export(List<DataColumn> columns, List<DataRow> rows, String tableName);
}

