package com.sqlai.core.db.model;

public record ForeignKey(
        String name,
        String column,
        String referencedTable,
        String referencedColumn
) {}
