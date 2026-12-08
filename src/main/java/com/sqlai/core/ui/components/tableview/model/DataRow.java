package com.sqlai.core.ui.components.tableview.model;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class DataRow {

    private final int rowIndex;
    private final ObservableList<Object> values;
    private final List<Object> originalValues;
    private boolean isNewRow;
    private boolean isDeleted;

    public DataRow(int rowIndex, List<Object> initialValues) {
        this.rowIndex = rowIndex;
        this.values = FXCollections.observableArrayList(initialValues != null ? initialValues : List.of());
        this.originalValues = new ArrayList<>(this.values);
        this.isNewRow = false;
        this.isDeleted = false;
    }

    public static DataRow createNewRow(int rowIndex, int columnCount) {
        List<Object> emptyValues = new ArrayList<>(columnCount);
        for (int i = 0; i < columnCount; i++) {
            emptyValues.add(null);
        }
        DataRow row = new DataRow(rowIndex, emptyValues);
        row.isNewRow = true;
        return row;
    }

    public int getRowIndex() {
        return rowIndex;
    }

    public ObservableList<Object> getValues() {
        return values;
    }

    public Object getValue(int columnIndex) {
        if (columnIndex >= 0 && columnIndex < values.size()) {
            return values.get(columnIndex);
        }
        return null;
    }

    public void setValue(int columnIndex, Object value) {
        while (values.size() <= columnIndex) {
            values.add(null);
        }
        values.set(columnIndex, value);
    }

    public Object getOriginalValue(int columnIndex) {
        if (columnIndex >= 0 && columnIndex < originalValues.size()) {
            return originalValues.get(columnIndex);
        }
        return null;
    }

    public boolean isDirty() {
        if (isNewRow || isDeleted) {
            return true;
        }
        if (values.size() != originalValues.size()) {
            return true;
        }
        for (int i = 0; i < values.size(); i++) {
            if (!Objects.equals(values.get(i), originalValues.get(i))) {
                return true;
            }
        }
        return false;
    }

    public boolean isCellDirty(int columnIndex) {
        if (isNewRow) {
            return true;
        }
        Object current = getValue(columnIndex);
        Object orig = getOriginalValue(columnIndex);
        return !Objects.equals(current, orig);
    }

    public void revert() {
        values.clear();
        values.addAll(originalValues);
        isDeleted = false;
    }

    public void commit() {
        originalValues.clear();
        originalValues.addAll(values);
        isNewRow = false;
        isDeleted = false;
    }

    public boolean isNewRow() {
        return isNewRow;
    }

    public void setNewRow(boolean newRow) {
        isNewRow = newRow;
    }

    public boolean isDeleted() {
        return isDeleted;
    }

    public void setDeleted(boolean deleted) {
        isDeleted = deleted;
    }
}

