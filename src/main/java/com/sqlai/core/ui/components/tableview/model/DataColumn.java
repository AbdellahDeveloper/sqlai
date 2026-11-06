package com.sqlai.core.ui.components.tableview.model;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;

public class DataColumn {

    private final int index;
    private final String name;
    private final String typeName;
    private final ColumnTypeCategory typeCategory;
    private final boolean primaryKey;
    private final boolean nullable;
    private final boolean autoIncrement;
    private final BooleanProperty visibleProperty = new SimpleBooleanProperty(true);

    public DataColumn(int index, String name, String typeName, ColumnTypeCategory typeCategory,
                      boolean primaryKey, boolean nullable, boolean autoIncrement) {
        this.index = index;
        this.name = name;
        this.typeName = typeName != null ? typeName : "VARCHAR";
        this.typeCategory = typeCategory != null ? typeCategory : ColumnTypeCategory.OTHER;
        this.primaryKey = primaryKey;
        this.nullable = nullable;
        this.autoIncrement = autoIncrement;
    }

    public int getIndex() {
        return index;
    }

    public String getName() {
        return name;
    }

    public String getTypeName() {
        return typeName;
    }

    public ColumnTypeCategory getTypeCategory() {
        return typeCategory;
    }

    public boolean isPrimaryKey() {
        return primaryKey;
    }

    public boolean isNullable() {
        return nullable;
    }

    public boolean isAutoIncrement() {
        return autoIncrement;
    }

    public BooleanProperty visibleProperty() {
        return visibleProperty;
    }

    public boolean isVisible() {
        return visibleProperty.get();
    }

    public void setVisible(boolean visible) {
        visibleProperty.set(visible);
    }
}

