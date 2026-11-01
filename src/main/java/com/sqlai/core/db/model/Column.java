package com.sqlai.core.db.model;

public record Column(
        String name,
        String typeName,
        int size,
        boolean nullable,
        boolean primaryKey,
        boolean autoIncrement
) {
    public Column(String name, String typeName) {
        this(name, typeName, 0, true, false, false);
    }
}
