package com.sqlai.core.db.model;

import java.util.List;

public record Table(
        String name,
        String type,
        String schema,
        List<Column> columns,
        List<PrimaryKey> primaryKeys,
        List<ForeignKey> foreignKeys,
        List<Index> indexes
) {
    public Table(String name, String type) {
        this(name, type, null, List.of(), List.of(), List.of(), List.of());
    }

    public Table(String name, String type, String schema) {
        this(name, type, schema, List.of(), List.of(), List.of(), List.of());
    }

    public Table(String name, String type, List<Column> columns, List<PrimaryKey> primaryKeys,
            List<ForeignKey> foreignKeys, List<Index> indexes) {
        this(name, type, null, columns, primaryKeys, foreignKeys, indexes);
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
