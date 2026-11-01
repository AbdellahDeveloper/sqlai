package com.sqlai.core.db.model;

import java.util.List;

public record Table(
        String name,
        String type,
        List<Column> columns,
        List<PrimaryKey> primaryKeys,
        List<ForeignKey> foreignKeys,
        List<Index> indexes
) {
    public Table(String name, String type) {
        this(name, type, List.of(), List.of(), List.of(), List.of());
    }

    public Table {
        columns = columns != null ? List.copyOf(columns) : List.of();
        primaryKeys = primaryKeys != null ? List.copyOf(primaryKeys) : List.of();
        foreignKeys = foreignKeys != null ? List.copyOf(foreignKeys) : List.of();
        indexes = indexes != null ? List.copyOf(indexes) : List.of();
    }

    public boolean isView() {
        return "VIEW".equalsIgnoreCase(type);
    }
}
