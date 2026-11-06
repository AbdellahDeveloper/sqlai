package com.sqlai.core.ui.components.tableview.dialect;

import com.sqlai.core.ui.components.tableview.model.DataQueryRequest;

public interface DatabaseDialectStrategy {

    String quoteIdentifier(String name);

    default String qualifyTable(String schema, String table) {
        if (schema != null && !schema.isBlank()) {
            return quoteIdentifier(schema) + "." + quoteIdentifier(table);
        }
        return quoteIdentifier(table);
    }

    default String buildSelectQuery(DataQueryRequest request) {
        StringBuilder sb = new StringBuilder();
        sb.append("SELECT * FROM ").append(qualifyTable(request.getSchemaName(), request.getTableName()));

        if (request.getFilterExpression() != null && !request.getFilterExpression().isBlank()) {
            sb.append(" WHERE (").append(request.getFilterExpression()).append(")");
        }

        if (request.getSortColumn() != null && !request.getSortColumn().isBlank()) {
            sb.append(" ORDER BY ").append(quoteIdentifier(request.getSortColumn()));
            sb.append(request.isSortAscending() ? " ASC" : " DESC");
        }

        if (request.getLimit() > 0) {
            sb.append(" LIMIT ").append(request.getLimit());
            if (request.getOffset() > 0) {
                sb.append(" OFFSET ").append(request.getOffset());
            }
        }

        return sb.toString();
    }

    default String buildCountQuery(DataQueryRequest request) {
        StringBuilder sb = new StringBuilder();
        sb.append("SELECT COUNT(*) FROM ").append(qualifyTable(request.getSchemaName(), request.getTableName()));

        if (request.getFilterExpression() != null && !request.getFilterExpression().isBlank()) {
            sb.append(" WHERE (").append(request.getFilterExpression()).append(")");
        }

        return sb.toString();
    }
}

