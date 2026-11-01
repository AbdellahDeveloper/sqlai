package com.sqlai.core.db.model;

public record Index(
        String name,
        String columnName,
        boolean unique,
        int ordinalPosition,
        boolean descending
) {
    public Index(String name, String columnName, boolean unique) {
        this(name, columnName, unique, 1, false);
    }
}
