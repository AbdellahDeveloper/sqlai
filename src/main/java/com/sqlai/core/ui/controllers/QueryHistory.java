package com.sqlai.core.ui.controllers;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

final class QueryHistory {
    private record Entry(LocalTime time, String database, String sql, String status) {
        @Override
        public String toString() {
            return time + " - " + database + " - " + status + " - " + sql.strip().lines().findFirst().orElse("");
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    void add(String database, String sql, String status) {
        entries.addFirst(new Entry(LocalTime.now().withNano(0), database, sql, status));
        if (entries.size() > 100) entries.removeLast();
    }

    boolean available() {
        return !entries.isEmpty();
    }

    void show(Consumer<String> insert) {
        var dialog = new Dialog<ButtonType>();
        dialog.setTitle("Query History");
        dialog.setHeaderText("Insert a previous query at the cursor");
        var search = new TextField();
        search.setPromptText("Search this session");
        var list = new ListView<Entry>();
        var preview = new TextArea();
        preview.setEditable(false);
        preview.setPrefRowCount(7);
        list.setPrefSize(620, 220);
        var pane = dialog.getDialogPane();
        pane.setContent(new VBox(8, search, list, preview));
        pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        var selection = list.getSelectionModel();
        pane.lookupButton(ButtonType.OK).disableProperty().bind(selection.selectedItemProperty().isNull());
        selection.selectedItemProperty().addListener((obs, old, value) -> preview.setText(value == null ? "" : value.sql()));
        search.textProperty().addListener((obs, old, text) -> {
            list.getItems().setAll(entries.stream().filter(e -> e.sql().toLowerCase().contains(text.toLowerCase())).toList());
            selection.selectFirst();
        });
        list.getItems().setAll(entries);
        selection.selectFirst();
        dialog.showAndWait().filter(ButtonType.OK::equals).ifPresent(ok -> insert.accept(selection.getSelectedItem().sql()));
    }
}
