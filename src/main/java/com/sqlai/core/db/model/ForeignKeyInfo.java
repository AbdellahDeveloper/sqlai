package main.java.com.sqlai.core.db.model;

public record ForeignKeyInfo(String name, String column, String referencedTable, String referencedColumn) {
}
