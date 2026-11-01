package com.sqlai.core.ui.components.sidebar;

public record DatabaseTreeNode(
        NodeType type,
        String name,
        String subtitle,
        Object payload
) {
    public enum NodeType {
        DATABASE,
        SCHEMA,
        TABLES_FOLDER,
        TABLE,
        COLUMNS_FOLDER,
        COLUMN,
        COLUMN_PK,
        FKS_FOLDER,
        FOREIGN_KEY,
        INDEXES_FOLDER,
        INDEX,
        CONSTRAINTS_FOLDER,
        CONSTRAINT,
        VIEWS_FOLDER,
        VIEW,
        LOADING,
        EMPTY,
        ERROR
    }

    public static DatabaseTreeNode of(NodeType type, String name) {
        return new DatabaseTreeNode(type, name, null, null);
    }

    public static DatabaseTreeNode of(NodeType type, String name, String subtitle) {
        return new DatabaseTreeNode(type, name, subtitle, null);
    }

    public static DatabaseTreeNode of(NodeType type, String name, String subtitle, Object payload) {
        return new DatabaseTreeNode(type, name, subtitle, payload);
    }
}
