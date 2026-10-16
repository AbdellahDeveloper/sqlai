package com.isoi.sqlstudio.model;

public record ColumnInfo(String name, String typeName, int size, boolean nullable, boolean primaryKey, boolean autoIncrement) {
}
