package com.sqlai.core.db.model;

public record Constraint(
        String name,
        String tableName,
        String type,
        String definition
) {
    public Constraint(String name, String type, String definition) {
        this(name, null, type, definition);
    }
}
