package com.sqlai.core.ui.components.tableview.model;

public enum ColumnTypeCategory {
    NUMBER,
    TEXT,
    DATE_TIME,
    BOOLEAN,
    BINARY,
    OTHER;

    public static ColumnTypeCategory fromSqlType(int sqlType, String typeName) {
        if (typeName != null) {
            String lower = typeName.toLowerCase();
            if (lower.contains("int") || lower.contains("dec") || lower.contains("num")
                    || lower.contains("float") || lower.contains("double") || lower.contains("real")
                    || lower.contains("serial")) {
                return NUMBER;
            }
            if (lower.contains("char") || lower.contains("text") || lower.contains("clob")
                    || lower.contains("string") || lower.contains("json")) {
                return TEXT;
            }
            if (lower.contains("date") || lower.contains("time") || lower.contains("year")) {
                return DATE_TIME;
            }
            if (lower.contains("bool") || lower.contains("bit")) {
                return BOOLEAN;
            }
            if (lower.contains("blob") || lower.contains("binary") || lower.contains("bytea")
                    || lower.contains("raw")) {
                return BINARY;
            }
        }
        return switch (sqlType) {
            case java.sql.Types.BIT, java.sql.Types.BOOLEAN -> BOOLEAN;
            case java.sql.Types.TINYINT, java.sql.Types.SMALLINT, java.sql.Types.INTEGER,
                 java.sql.Types.BIGINT, java.sql.Types.FLOAT, java.sql.Types.REAL,
                 java.sql.Types.DOUBLE, java.sql.Types.NUMERIC, java.sql.Types.DECIMAL -> NUMBER;
            case java.sql.Types.CHAR, java.sql.Types.VARCHAR, java.sql.Types.LONGVARCHAR,
                 java.sql.Types.NCHAR, java.sql.Types.NVARCHAR, java.sql.Types.LONGNVARCHAR,
                 java.sql.Types.CLOB, java.sql.Types.NCLOB -> TEXT;
            case java.sql.Types.DATE, java.sql.Types.TIME, java.sql.Types.TIMESTAMP,
                 java.sql.Types.TIME_WITH_TIMEZONE, java.sql.Types.TIMESTAMP_WITH_TIMEZONE -> DATE_TIME;
            case java.sql.Types.BINARY, java.sql.Types.VARBINARY, java.sql.Types.LONGVARBINARY,
                 java.sql.Types.BLOB -> BINARY;
            default -> OTHER;
        };
    }
}

