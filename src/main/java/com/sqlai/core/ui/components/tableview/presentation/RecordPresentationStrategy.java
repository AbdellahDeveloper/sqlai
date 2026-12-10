package com.sqlai.core.ui.components.tableview.presentation;

import com.sqlai.core.ui.components.tableview.model.ColumnTypeCategory;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;
import com.sqlai.core.ui.components.tableview.model.QueryResult;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

public class RecordPresentationStrategy implements ViewPresentationStrategy {

    private final VBox container = new VBox(6);
    private final TableView<RecordFieldEntry> recordTable = new TableView<>();
    private final ObservableList<RecordFieldEntry> fieldEntries = FXCollections.observableArrayList();
    private final Label recordCounterLabel = new Label("Record 0 of 0");
    private final Button prevBtn = new Button();
    private final Button nextBtn = new Button();

    private QueryResult currentResult;
    private List<DataColumn> currentColumns;
    private int currentRecordIndex = 0;
    private BiConsumer<DataRow, Integer> cellEditCallback;

    public RecordPresentationStrategy() {
        prevBtn.setGraphic(new FontIcon("fas-chevron-left"));
        nextBtn.setGraphic(new FontIcon("fas-chevron-right"));

        prevBtn.setOnAction(e -> navigateRecord(-1));
        nextBtn.setOnAction(e -> navigateRecord(1));

        HBox navBar = new HBox(10, prevBtn, recordCounterLabel, nextBtn);
        navBar.setAlignment(Pos.CENTER_LEFT);
        navBar.setPadding(new Insets(6));

        recordTable.setEditable(true);

        TableColumn<RecordFieldEntry, String> colNameCol = new TableColumn<>("Column");
        colNameCol.setPrefWidth(180);
        colNameCol.setEditable(false);
        colNameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().columnName()));

        TableColumn<RecordFieldEntry, String> colTypeCol = new TableColumn<>("Type");
        colTypeCol.setPrefWidth(120);
        colTypeCol.setEditable(false);
        colTypeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().typeName()));

        TableColumn<RecordFieldEntry, Object> colValCol = new TableColumn<>("Value");
        colValCol.setPrefWidth(300);
        colValCol.setEditable(true);
        colValCol.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().value()));
        colValCol.setCellFactory(col -> new EditableRecordTableCell());

        recordTable.getColumns().addAll(colNameCol, colTypeCol, colValCol);
        recordTable.setItems(fieldEntries);
        VBox.setVgrow(recordTable, Priority.ALWAYS);

        container.getChildren().addAll(navBar, recordTable);
        container.setPadding(new Insets(4));
    }

    public void setCellEditCallback(BiConsumer<DataRow, Integer> callback) {
        this.cellEditCallback = callback;
    }

    public void setEditable(boolean editable) {
        recordTable.setEditable(editable);
    }

    @Override
    public String getName() {
        return "Record";
    }

    @Override
    public String getIconLiteral() {
        return "fas-id-card";
    }

    @Override
    public Node getViewNode() {
        return container;
    }

    @Override
    public void updateData(QueryResult result, List<DataColumn> columns) {
        this.currentResult = result;
        this.currentColumns = columns;
        this.currentRecordIndex = 0;
        displayCurrentRecord();
    }

    @Override
    public void onSelectedRowChanged(DataRow row) {
        if (currentResult != null && row != null) {
            int idx = currentResult.rows().indexOf(row);
            if (idx >= 0) {
                this.currentRecordIndex = idx;
                displayCurrentRecord();
            }
        }
    }

    private void navigateRecord(int delta) {
        if (currentResult == null || currentResult.rows().isEmpty()) {
            return;
        }
        int next = currentRecordIndex + delta;
        if (next >= 0 && next < currentResult.rows().size()) {
            currentRecordIndex = next;
            displayCurrentRecord();
        }
    }

    private void displayCurrentRecord() {
        fieldEntries.clear();
        if (currentResult == null || currentResult.rows().isEmpty() || currentColumns == null) {
            recordCounterLabel.setText("Record 0 of 0");
            prevBtn.setDisable(true);
            nextBtn.setDisable(true);
            return;
        }

        int total = currentResult.rows().size();
        recordCounterLabel.setText("Record " + (currentRecordIndex + 1) + " of " + total);
        prevBtn.setDisable(currentRecordIndex <= 0);
        nextBtn.setDisable(currentRecordIndex >= total - 1);

        DataRow row = currentResult.rows().get(currentRecordIndex);
        for (DataColumn col : currentColumns) {
            fieldEntries.add(new RecordFieldEntry(col, row));
        }
    }

    private void onRecordCellEdited(RecordFieldEntry entry, Object newValue) {
        if (entry.row() != null && entry.column() != null) {
            DataRow row = entry.row();
            DataColumn col = entry.column();
            row.setValue(col.getIndex(), newValue);
            if (cellEditCallback != null) {
                cellEditCallback.accept(row, col.getIndex());
            }
        } else {
            entry.setValue(newValue);
        }
    }

    public static class RecordFieldEntry {
        private final DataColumn column;
        private final DataRow row;
        private final String fallbackName;
        private final String fallbackType;
        private Object fallbackValue;

        public RecordFieldEntry(DataColumn column, DataRow row) {
            this.column = column;
            this.row = row;
            this.fallbackName = null;
            this.fallbackType = null;
            this.fallbackValue = null;
        }

        public RecordFieldEntry(String name, String type, String value) {
            this.column = null;
            this.row = null;
            this.fallbackName = name;
            this.fallbackType = type;
            this.fallbackValue = value;
        }

        public RecordFieldEntry(String name, String type, Object value) {
            this.column = null;
            this.row = null;
            this.fallbackName = name;
            this.fallbackType = type;
            this.fallbackValue = value;
        }

        public DataColumn column() {
            return column;
        }

        public DataRow row() {
            return row;
        }

        public String name() {
            return columnName();
        }

        public String type() {
            return typeName();
        }

        public String columnName() {
            return column != null ? column.getName() : fallbackName;
        }

        public String typeName() {
            return column != null ? column.getTypeName() : fallbackType;
        }

        public Object value() {
            return (row != null && column != null) ? row.getValue(column.getIndex()) : fallbackValue;
        }

        public void setValue(Object value) {
            if (row != null && column != null) {
                row.setValue(column.getIndex(), value);
            } else {
                this.fallbackValue = value;
            }
        }

        public boolean isDirty() {
            return row != null && column != null && row.isCellDirty(column.getIndex());
        }
    }

    private class EditableRecordTableCell extends TableCell<RecordFieldEntry, Object> {
        private TextField textField;

        @Override
        public void startEdit() {
            if (!isEmpty()) {
                super.startEdit();
                createTextField();
                setText(null);
                setGraphic(textField);
                textField.selectAll();
                textField.requestFocus();
            }
        }

        @Override
        public void cancelEdit() {
            super.cancelEdit();
            setText(formatValue(getItem()));
            setGraphic(null);
        }

        @Override
        protected void updateItem(Object item, boolean empty) {
            super.updateItem(item, empty);
            if (empty) {
                setText(null);
                setGraphic(null);
                setStyle("");
            } else if (isEditing()) {
                if (textField != null) {
                    textField.setText(item != null ? item.toString() : "");
                }
                setText(null);
                setGraphic(textField);
            } else {
                setGraphic(null);
                RecordFieldEntry entry = getTableRow() != null ? getTableRow().getItem() : null;
                boolean isDirty = entry != null && entry.isDirty();

                if (item == null) {
                    setText("[NULL]");
                    String bg = isDirty ? "#fef9c3" : (getIndex() % 2 == 1 ? "#f8fafc" : "#ffffff");
                    setStyle("-fx-text-fill: #94a3b8; -fx-font-style: italic; -fx-background-color: " + bg + ";");
                } else {
                    setText(item.toString());
                    String bg = isDirty ? "#fef9c3" : (getIndex() % 2 == 1 ? "#f8fafc" : "#ffffff");
                    setStyle("-fx-background-color: " + bg + "; -fx-text-fill: #1e293b;");
                }
            }
        }

        private String formatValue(Object val) {
            return val == null ? "[NULL]" : val.toString();
        }

        private void createTextField() {
            Object current = getItem();
            textField = new TextField(current != null ? current.toString() : "");
            textField.setMinWidth(this.getWidth() - this.getGraphicTextGap() * 2);
            textField.setOnAction(e -> commitChange());
            textField.focusedProperty().addListener((obs, wasFocused, isNowFocused) -> {
                if (!isNowFocused && isEditing()) {
                    commitChange();
                }
            });
        }

        private void commitChange() {
            String newText = textField.getText();
            RecordFieldEntry entry = getTableRow() != null ? getTableRow().getItem() : null;
            if (entry != null) {
                Object oldVal = getItem();
                ColumnTypeCategory cat = entry.column() != null ? entry.column().getTypeCategory() : ColumnTypeCategory.TEXT;
                Object parsedVal = parseValue(newText, cat);
                if (!Objects.equals(oldVal, parsedVal)) {
                    commitEdit(parsedVal);
                    onRecordCellEdited(entry, parsedVal);
                } else {
                    cancelEdit();
                }
            } else {
                cancelEdit();
            }
        }

        private Object parseValue(String text, ColumnTypeCategory category) {
            if (text == null || text.isBlank() || "[NULL]".equalsIgnoreCase(text.trim())) {
                return null;
            }
            if (category == ColumnTypeCategory.NUMBER) {
                try {
                    if (text.contains(".")) {
                        return Double.parseDouble(text);
                    }
                    return Long.parseLong(text);
                } catch (NumberFormatException ignored) {
                }
            }
            return text;
        }
    }
}
