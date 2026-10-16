package com.isoi.sqlstudio.model;

public record ForeignKeyInfo(String name, String column, String referencedTable, String referencedColumn) {
}
