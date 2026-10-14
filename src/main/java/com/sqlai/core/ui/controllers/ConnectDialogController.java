package com.sqlai.core.ui.controllers;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.DatabaseRegistry;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.stage.Stage;
import javafx.util.StringConverter;

public class ConnectDialogController {

    @FXML
    private ComboBox<DatabaseProvider> dbTypeComboBox;

    @FXML
    private ToggleGroup connectByGroup;

    @FXML
    private RadioButton hostRadio;

    @FXML
    private RadioButton urlRadio;

    @FXML
    private TextField connectionStringField;

    @FXML
    private TextField hostField;

    @FXML
    private TextField portField;

    @FXML
    private TextField usernameField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private CheckBox noPasswordCheckBox;

    @FXML
    private Button testBtn;

    @FXML
    private Button cancelBtn;

    @FXML
    private Button submitBtn;

    private ConnectionController parentController;
    private Stage parentStage;

    @FXML
    public void initialize() {
        if (dbTypeComboBox != null) {
            dbTypeComboBox.setConverter(new StringConverter<>() {
                @Override
                public String toString(DatabaseProvider provider) {
                    return provider != null ? provider.getDisplayName() : "";
                }

                @Override
                public DatabaseProvider fromString(String string) {
                    return DatabaseRegistry.getByDisplayName(string).orElse(null);
                }
            });

            dbTypeComboBox.getItems().setAll(DatabaseRegistry.getAvailableProviders());
            if (!dbTypeComboBox.getItems().isEmpty()) {
                dbTypeComboBox.getSelectionModel().selectFirst();
                DatabaseProvider initial = dbTypeComboBox.getSelectionModel().getSelectedItem();
                if (initial != null) {
                    if (portField != null) portField.setText(String.valueOf(initial.getDefaultPort()));
                    if (usernameField != null) usernameField.setText(initial.getDefaultUsername());
                    if (connectionStringField != null) connectionStringField.setPromptText(initial.getConnectionStringTemplate());
                }
            }

            dbTypeComboBox.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, provider) -> {
                if (provider == null || provider.equals(oldVal)) return;
                if (portField != null) portField.setText(String.valueOf(provider.getDefaultPort()));
                if (usernameField != null) usernameField.setText(provider.getDefaultUsername());
                if (connectionStringField != null) connectionStringField.setPromptText(provider.getConnectionStringTemplate());
            });
        }

        if (connectByGroup != null) {
            connectByGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
                boolean isUrl = urlRadio != null && urlRadio.isSelected();
                if (connectionStringField != null) connectionStringField.setDisable(!isUrl);
                if (hostField != null) hostField.setDisable(isUrl);
                if (portField != null) portField.setDisable(isUrl);
                if (usernameField != null) usernameField.setDisable(isUrl);
                if (noPasswordCheckBox != null) noPasswordCheckBox.setDisable(isUrl);
                if (passwordField != null) {
                    boolean isNoPass = noPasswordCheckBox != null && noPasswordCheckBox.isSelected();
                    passwordField.setDisable(isUrl || isNoPass);
                }
            });
        }

        if (noPasswordCheckBox != null) {
            noPasswordCheckBox.selectedProperty().addListener((obs, oldVal, isNoPassword) -> {
                if (passwordField != null) {
                    boolean isUrl = urlRadio != null && urlRadio.isSelected();
                    passwordField.setDisable(isUrl || isNoPassword);
                    if (isNoPassword) passwordField.clear();
                }
            });
        }
    }

    public void setParentController(ConnectionController parentController, Stage parentStage) {
        this.parentController = parentController;
        this.parentStage = parentStage;
    }

    @FXML
    private void handleTestConnection(ActionEvent event) {}

    @FXML
    private void handleSubmit(ActionEvent event) {
        closeDialog();
    }

    @FXML
    private void handleCancel(ActionEvent event) {
        closeDialog();
    }

    private void closeDialog() {
        if (cancelBtn != null && cancelBtn.getScene() != null && cancelBtn.getScene().getWindow() != null) {
            ((Stage) cancelBtn.getScene().getWindow()).close();
        } else if (submitBtn != null && submitBtn.getScene() != null && submitBtn.getScene().getWindow() != null) {
            ((Stage) submitBtn.getScene().getWindow()).close();
        }
    }
}
