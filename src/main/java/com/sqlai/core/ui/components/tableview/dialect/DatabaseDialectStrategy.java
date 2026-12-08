package com.sqlai.core.ui.components.tableview.dialect;

import com.sqlai.core.ui.components.tableview.model.DataQueryRequest;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public interface DatabaseDialectStrategy {

    String quoteIdentifier(String name);

    default String buildLikePredicate(String columnName, String sqlPattern, char escapeChar) {
        String lowerPattern = sqlPattern.toLowerCase(Locale.ROOT);
        return "LOWER(CAST(" + quoteIdentifier(columnName) + " AS TEXT)) LIKE '" + lowerPattern
                + "' ESCAPE '" + escapeChar + "'";
    }

    default String buildQuickSearchExpression(String searchTerm, List<String> columnNames) {
        if (searchTerm == null || searchTerm.isBlank() || columnNames == null || columnNames.isEmpty()) {
            return searchTerm;
        }
        String escaped = searchTerm.trim().toLowerCase(Locale.ROOT).replace("'", "''");
        String pattern = "'%" + escaped + "%'";
        return columnNames.stream()
                .map(col -> "LOWER(CAST(" + quoteIdentifier(col) + " AS TEXT)) LIKE " + pattern)
                .collect(Collectors.joining(" OR "));
    }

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

