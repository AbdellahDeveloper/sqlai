package com.sqlai.harness.ui;

import java.util.List;
import com.sqlai.harness.model.ModelConfig;
import java.util.Optional;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.Dialog;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.VBox;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;

final class ModelSelectorPopover {
    static Optional<ModelConfig> show(Button selector, List<ModelConfig> models, ModelConfig selected) {
        var dialog = new Dialog<ModelConfig>();
        dialog.initOwner(selector.getScene().getWindow());
        dialog.setTitle("Find model");
        var search = new TextField();
        search.setPromptText("Search models and providers");
        var filtered = new FilteredList<>(FXCollections.observableArrayList(models));
        var list = new ListView<>(filtered);
        list.getSelectionModel().select(selected);
        dialog.setOnShown(event -> {
            search.requestFocus();
            list.scrollTo(list.getSelectionModel().getSelectedIndex());
        });
        search.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DOWN) {
                list.requestFocus();
                event.consume();
            }
        });
        search.textProperty().addListener((obs, old, value) -> {
            filtered.setPredicate(model -> model.matchesSearch(value));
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
        return dialog.showAndWait();
    }
}
