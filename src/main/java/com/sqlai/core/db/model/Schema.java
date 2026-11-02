package com.sqlai.core.db.model;

public record Schema(
        String name,
        String catalog,
        boolean isDefault
) {
    public Schema(String name) {
        this(name, null, false);
    }
}
