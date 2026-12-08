package com.sqlai.core.ui.components.tableview.model;

import java.time.LocalDateTime;
import java.util.List;

public record QueryResult(
        List<DataColumn> columns,
        List<DataRow> rows,
        int totalRowCount,
        long queryTimeMs,
        long fetchTimeMs,
        LocalDateTime fetchedAt
) {
    public QueryResult(List<DataColumn> columns, List<DataRow> rows, int totalRowCount,
                       long queryTimeMs, long fetchTimeMs) {
        this(columns, rows, totalRowCount, queryTimeMs, fetchTimeMs, LocalDateTime.now());
    }
}

