package com.sqlai.core.ui.components.tableview.dialect;

import java.util.List;
import java.util.stream.Collectors;

public class PostgreSqlDialectStrategy implements DatabaseDialectStrategy {

    @Override
    public String quoteIdentifier(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        return "\"" + name.replace("\"", "\"\"") + "\"";
    }

    @Override
    public String buildLikePredicate(String columnName, String sqlPattern, char escapeChar) {
        return "CAST(" + quoteIdentifier(columnName) + " AS TEXT) ILIKE '" + sqlPattern
                + "' ESCAPE '" + escapeChar + "'";
    }

    @Override
    public String buildQuickSearchExpression(String searchTerm, List<String> columnNames) {
        if (searchTerm == null || searchTerm.isBlank() || columnNames == null || columnNames.isEmpty()) {
            return searchTerm;
        }
        String escaped = searchTerm.trim().replace("'", "''");
        String pattern = "'%" + escaped + "%'";
        return columnNames.stream()
                .map(col -> "CAST(" + quoteIdentifier(col) + " AS TEXT) ILIKE " + pattern)
                .collect(Collectors.joining(" OR "));
    }
}

