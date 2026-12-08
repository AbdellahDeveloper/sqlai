package com.sqlai.core.ui.components.tableview.dialect;

public final class DialectStrategyFactory {

    private static final MySqlDialectStrategy MYSQL = new MySqlDialectStrategy();
    private static final PostgreSqlDialectStrategy POSTGRESQL = new PostgreSqlDialectStrategy();
    private static final DefaultDialectStrategy DEFAULT = new DefaultDialectStrategy();

    private DialectStrategyFactory() {
    }

    public static DatabaseDialectStrategy getStrategy(String dbType) {
        if (dbType == null) {
            return DEFAULT;
        }
        String lower = dbType.toLowerCase();
        if (lower.contains("mysql") || lower.contains("mariadb")) {
            return MYSQL;
        }
        if (lower.contains("postgres") || lower.contains("pg")) {
            return POSTGRESQL;
        }
        return DEFAULT;
    }
}

