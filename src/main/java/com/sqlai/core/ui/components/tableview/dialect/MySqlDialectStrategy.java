package com.sqlai.core.ui.components.tableview.dialect;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public class MySqlDialectStrategy implements DatabaseDialectStrategy {

    @Override
    public String quoteIdentifier(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        return "`" + name.replace("`", "``") + "`";
    }

    @Override
    public String buildLikePredicate(String columnName, String sqlPattern, char escapeChar) {
        String lowerPattern = sqlPattern.toLowerCase(Locale.ROOT);
        return "LOWER(CAST(" + quoteIdentifier(columnName) + " AS CHAR)) LIKE '" + lowerPattern
                + "' ESCAPE '" + escapeChar + "'";
    }

    @Override
    public String buildQuickSearchExpression(String searchTerm, List<String> columnNames) {
        if (searchTerm == null || searchTerm.isBlank() || columnNames == null || columnNames.isEmpty()) {
            return searchTerm;
        }
        String escaped = searchTerm.trim().toLowerCase(Locale.ROOT).replace("'", "''");
        String pattern = "'%" + escaped + "%'";
        return columnNames.stream()
                .map(col -> "LOWER(CAST(" + quoteIdentifier(col) + " AS CHAR)) LIKE " + pattern)
                .collect(Collectors.joining(" OR "));
    }
}

