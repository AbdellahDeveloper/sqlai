package com.sqlai.core.ui.components.tableview.presentation;

import com.sqlai.core.ui.components.tableview.factory.TypeBadgeFactory;
import com.sqlai.core.ui.components.tableview.model.ColumnTypeCategory;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import com.sqlai.core.ui.components.tableview.model.DataRow;
import com.sqlai.core.ui.components.tableview.model.QueryResult;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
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
import java.util.function.Consumer;

public class GridPresentationStrategy implements ViewPresentationStrategy {

    private final TableView<DataRow> tableView = new TableView<>();
    private final ObservableList<DataRow> rows = FXCollections.observableArrayList();
    private BiConsumer<DataRow, Integer> cellEditCallback;
    private BiConsumer<String, Boolean> sortCallback;
    private Consumer<DataRow> rowSelectCallback;
    private Runnable addRowCallback;
    private Runnable duplicateRowCallback;
    private Runnable deleteRowCallback;
    private boolean readOnly;

    public GridPresentationStrategy() {
        tableView.setItems(rows);
        tableView.setEditable(true);
        tableView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tableView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (rowSelectCallback != null) {
                rowSelectCallback.accept(newVal);
            }
        });

        tableView.setRowFactory(tv -> {
            TableRow<DataRow> row = new TableRow<>();
            if (!readOnly) {
                ContextMenu rowMenu = createRowContextMenu();
                ContextMenu emptyMenu = createEmptyContextMenu();

                row.setOnContextMenuRequested(e -> {
                    if (row.isEmpty()) {
                        tv.getSelectionModel().clearSelection();
                    } else if (!tv.getSelectionModel().isSelected(row.getIndex())) {
                        tv.getSelectionModel().clearAndSelect(row.getIndex());
                    }
                });

                row.contextMenuProperty().bind(
                        Bindings.when(row.emptyProperty())
                                .then(emptyMenu)
                                .otherwise(rowMenu)
                );
            }
            return row;
        });

        ContextMenu tableEmptyMenu = createEmptyContextMenu();
        tableView.setOnContextMenuRequested(e -> {
            if (!readOnly && tableView.getSelectionModel().isEmpty()) {
                tableEmptyMenu.show(tableView, e.getScreenX(), e.getScreenY());
            }
        });

        VBox.setVgrow(tableView, Priority.ALWAYS);
    }

    public ContextMenu createRowContextMenu() {
        ContextMenu menu = new ContextMenu();
        MenuItem duplicateItem = new MenuItem("Duplicate");
        duplicateItem.setGraphic(new FontIcon("fas-copy"));
        duplicateItem.setOnAction(e -> {
            if (duplicateRowCallback != null) {
                duplicateRowCallback.run();
            }
        });

        MenuItem deleteItem = new MenuItem("Delete");
        deleteItem.setGraphic(new FontIcon("fas-minus"));
        deleteItem.setOnAction(e -> {
            if (deleteRowCallback != null) {
                deleteRowCallback.run();
            }
        });
        menu.getItems().addAll(duplicateItem, deleteItem);
        return menu;
    }

    public ContextMenu createEmptyContextMenu() {
        ContextMenu menu = new ContextMenu();
        MenuItem addRowItem = new MenuItem("Add Row");
        addRowItem.setGraphic(new FontIcon("fas-plus"));
        addRowItem.setOnAction(e -> {
            if (addRowCallback != null) {
                addRowCallback.run();
            }
        });
        menu.getItems().add(addRowItem);
        return menu;
    }

    public void setAddRowCallback(Runnable callback) {
        this.addRowCallback = callback;
    }

    public void setDuplicateRowCallback(Runnable callback) {
        this.duplicateRowCallback = callback;
    }

    public void setDeleteRowCallback(Runnable callback) {
        this.deleteRowCallback = callback;
    }

    public void setCellEditCallback(BiConsumer<DataRow, Integer> callback) {
        this.cellEditCallback = callback;
    }

    public void setSortCallback(BiConsumer<String, Boolean> callback) {
        this.sortCallback = callback;
    }

    public void setRowSelectCallback(Consumer<DataRow> callback) {
        this.rowSelectCallback = callback;
    }

    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
        tableView.setEditable(!readOnly);
    }

    public TableView<DataRow> getTableView() {
        return tableView;
    }

    public ObservableList<DataRow> getRows() {
        return rows;
    }

    @Override
    public String getName() {
        return "Grid";
    }

    @Override
    public String getIconLiteral() {
        return "fas-th";
    }

    @Override
    public Node getViewNode() {
        return tableView;
    }

    @Override
    public void updateData(QueryResult result, List<DataColumn> columns) {
        tableView.getColumns().clear();
        rows.setAll(result.rows());

        TableColumn<DataRow, String> rowNumCol = new TableColumn<>("#");
        rowNumCol.setPrefWidth(48);
        rowNumCol.setSortable(false);
        rowNumCol.setReorderable(false);
        rowNumCol.setCellValueFactory(data ->
                new SimpleStringProperty(String.valueOf(rows.indexOf(data.getValue()) + 1)));
        rowNumCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("-fx-background-color: #f8fafc; -fx-alignment: CENTER;");
                } else {
                    setText(item);
                    setStyle("-fx-background-color: #f1f5f9; -fx-alignment: CENTER; -fx-text-fill: #64748b; -fx-font-size: 0.92em;");
                }
            }
        });
        tableView.getColumns().add(rowNumCol);

        for (DataColumn col : columns) {
            TableColumn<DataRow, Object> tableCol = new TableColumn<>();
            var header = TypeBadgeFactory.createHeaderGraphic(col);
            tableCol.setGraphic(header);
            tableCol.setPrefWidth(Math.max(120, col.getName().length() * 11 + 45));
            header.layoutBoundsProperty().addListener((obs, old, bounds) -> {
                double minimum = Math.ceil(header.prefWidth(-1)) + 16;
                if (minimum > tableCol.getWidth()) tableCol.setPrefWidth(minimum);
            });
            tableCol.setSortable(false);

            col.visibleProperty().addListener((obs, oldVal, newVal) -> tableCol.setVisible(newVal));
            tableCol.setVisible(col.isVisible());

            ContextMenu headerMenu = createHeaderContextMenu(col);
            tableCol.setContextMenu(headerMenu);

            tableCol.setCellValueFactory(data ->
                    new SimpleObjectProperty<>(data.getValue().getValue(col.getIndex())));

            tableCol.setCellFactory(c -> new EditableDataTableCell(col, cellEditCallback));

            tableView.getColumns().add(tableCol);
        }
    }

    private ContextMenu createHeaderContextMenu(DataColumn col) {
        ContextMenu menu = new ContextMenu();

        MenuItem sortAsc = new MenuItem("Sort Ascending");
        sortAsc.setGraphic(new FontIcon("fas-sort-amount-up"));
        sortAsc.setOnAction(e -> {
            if (sortCallback != null) sortCallback.accept(col.getName(), true);
        });

        MenuItem sortDesc = new MenuItem("Sort Descending");
        sortDesc.setGraphic(new FontIcon("fas-sort-amount-down"));
        sortDesc.setOnAction(e -> {
            if (sortCallback != null) sortCallback.accept(col.getName(), false);
        });

        MenuItem clearSort = new MenuItem("Clear Sorting");
        clearSort.setGraphic(new FontIcon("fas-sort"));
        clearSort.setOnAction(e -> {
            if (sortCallback != null) sortCallback.accept(null, true);
        });

        MenuItem hideCol = new MenuItem("Hide Column");
        hideCol.setGraphic(new FontIcon("fas-eye-slash"));
        hideCol.setOnAction(e -> col.setVisible(false));

        menu.getItems().addAll(sortAsc, sortDesc, clearSort, new SeparatorMenuItem(), hideCol);
        return menu;
    }

    private static class EditableDataTableCell extends TableCell<DataRow, Object> {
        private final DataColumn dataColumn;
        private final BiConsumer<DataRow, Integer> onCellEdited;
        private TextField textField;

        public EditableDataTableCell(DataColumn dataColumn, BiConsumer<DataRow, Integer> onCellEdited) {
            this.dataColumn = dataColumn;
            this.onCellEdited = onCellEdited;
        }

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
                DataRow row = getTableRow() != null ? getTableRow().getItem() : null;
                boolean isDirty = row != null && row.isCellDirty(dataColumn.getIndex());

                if (item == null) {
                    setText("[NULL]");
                    String bg = isDirty ? "#fef9c3" : (getIndex() % 2 == 1 ? "#f8fafc" : "#ffffff");
                    setStyle("-fx-text-fill: #94a3b8; -fx-font-style: italic; -fx-background-color: " + bg + ";");
                } else {
                    setText(item.toString());
                    String align = dataColumn.getTypeCategory() == ColumnTypeCategory.NUMBER ? "RIGHT" : "LEFT";
                    String bg = isDirty ? "#fef9c3" : (getIndex() % 2 == 1 ? "#f8fafc" : "#ffffff");
                    setStyle("-fx-alignment: CENTER-" + align + "; -fx-background-color: " + bg + "; -fx-text-fill: #1e293b;");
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
            DataRow row = getTableRow() != null ? getTableRow().getItem() : null;
            if (row != null) {
                Object oldVal = getItem();
                Object parsedVal = parseValue(newText, dataColumn.getTypeCategory());
                if (!Objects.equals(oldVal, parsedVal)) {
                    row.setValue(dataColumn.getIndex(), parsedVal);
                    commitEdit(parsedVal);
                    if (onCellEdited != null) {
                        onCellEdited.accept(row, dataColumn.getIndex());
                    }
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

