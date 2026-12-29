package com.sqlai.harness.ui;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.Optional;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.control.ListView;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Dialog;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.VBox;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;

final class SearchPicker {
    private SearchPicker() {}

    static <T> Optional<T> show(Button selector, String title, String hint, List<T> items, T selected,
                                BiPredicate<T, String> matches) {
        var dialog = create(title, hint, items, selected, matches);
        dialog.initOwner(selector.getScene().getWindow());
        AgentWindowSize.from(selector).apply(dialog.getDialogPane(), 42, 9 + Math.clamp(items.size(), 4, 11) * 2.45);
        return dialog.showAndWait();
    }

    static <T> Dialog<T> create(String title, String hint, List<T> items, T selected,
                                BiPredicate<T, String> matches) {
        var dialog = new Dialog<T>();
        dialog.setTitle(title);
        dialog.setResizable(true);
        var search = new TextField();
        search.setPromptText(hint);
        var filtered = new FilteredList<>(FXCollections.observableArrayList(items));
        var list = new ListView<>(filtered);
        VBox.setVgrow(list, javafx.scene.layout.Priority.ALWAYS);
        list.setCellFactory(view -> AgentWindowSize.wrap(view, new javafx.scene.control.ListCell<T>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.toString());
            }
        }));
        list.setPlaceholder(new Label(items.isEmpty() ? "Nothing saved yet" : "No matches"));
        if (selected == null) {
            list.getSelectionModel().selectFirst();
        } else {
            list.getSelectionModel().select(selected);
        }
        dialog.setOnShown(event -> {
            search.requestFocus();
            if (!list.getSelectionModel().isEmpty()) {
                list.scrollTo(list.getSelectionModel().getSelectedIndex());
            }
        });
        search.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DOWN) {
                list.requestFocus();
                event.consume();
            }
        });
        search.textProperty().addListener((obs, old, value) -> {
            filtered.setPredicate(item -> matches.test(item, value.strip()));
            list.getSelectionModel().selectFirst();
        });
        dialog.getDialogPane().setContent(new VBox(8, search, list));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(type -> type == ButtonType.OK ? list.getSelectionModel().getSelectedItem() : null);
        var accept = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        accept.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        list.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && event.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                accept.fire();
            }
        });
        return dialog;
    }
}
