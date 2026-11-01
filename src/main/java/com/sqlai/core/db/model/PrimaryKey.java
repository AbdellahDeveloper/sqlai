package com.sqlai.core.db.model;

public record PrimaryKey(
        String constraintName,
        String columnName,
        int keySeq
) {
    public PrimaryKey(String columnName) {
        this("PRIMARY", columnName, 1);
    }
}
