package com.sqlai.core.ui.controllers;

import static com.sqlai.core.logging.LogCategory.PROJECT;

import static com.sqlai.core.logging.LogCategory.CONNECTION;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.DatabaseRegistry;
import com.sqlai.core.db.connections.ConnectionLog;
import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.service.DefaultProjectService;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;

import javafx.concurrent.Task;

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
    private TextField projectNameField;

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
    private void handleTestConnection(ActionEvent event) {
        DatabaseProvider provider = dbTypeComboBox != null ? dbTypeComboBox.getValue() : null;
        if (provider == null) {
            AlertNotificationService.getInstance().show(CONNECTION, NotificationType.WARNING, "Please select a database provider.");
            return;
        }

        ConnectionConfig config = buildConnectionConfig();
        if (config == null) return;

        setBusy(true);

        Task<Boolean> testTask = new Task<>() {
            @Override
            protected Boolean call() {
                return ConnectionLog.test(provider, config);
            }
        };

        testTask.setOnSucceeded(e -> setBusy(false));
        testTask.setOnFailed(e -> {
            setBusy(false);
            Throwable ex = testTask.getException();
            AlertNotificationService.getInstance().show(CONNECTION,
                NotificationType.ERROR,
                "An unexpected error occurred while testing connection: " + (ex != null ? ex.getMessage() : "Unknown error"),
                ex
            );
        });

        Thread thread = new Thread(testTask, "db-test-connection-thread");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void handleSubmit(ActionEvent event) {
        DatabaseProvider provider = dbTypeComboBox != null ? dbTypeComboBox.getValue() : null;
        if (provider == null) {
            AlertNotificationService.getInstance().show(CONNECTION, NotificationType.WARNING, "Please select a database provider.");
            return;
        }

        ConnectionConfig config = buildConnectionConfig();
        if (config == null) return;

        String rawName = projectNameField != null ? projectNameField.getText().trim() : "";
        if (rawName.isEmpty()) {
            rawName = provider.getDisplayName() + " Project";
        }

        if (DefaultProjectService.getInstance().projectExists(rawName)) {
            AlertNotificationService.getInstance().show(PROJECT,
                NotificationType.WARNING,
                "A project named '" + rawName + "' already exists. Please choose a unique name."
            );
            return;
        }

        final String finalProjectName = rawName;
        setBusy(true);

        Task<Boolean> submitTask = new Task<>() {
            @Override
            protected Boolean call() {
                return ConnectionLog.test(provider, config);
            }
        };

        submitTask.setOnSucceeded(e -> {
            setBusy(false);
            Boolean success = submitTask.getValue();
            if (Boolean.TRUE.equals(success)) {
                try {
                    Project project = DefaultProjectService.getInstance().createProject(
                        finalProjectName,
                        provider.getDisplayName(),
                        config
                    );
                    if (parentController != null) {
                        parentController.addCard(project);
                    }
                    closeDialog();
                } catch (Exception ex) {
                    AlertNotificationService.getInstance().show(PROJECT,
                        NotificationType.ERROR,
                        "Failed to save project: " + ex.getMessage(),
                        ex
                    );
                }
            }
        });

        submitTask.setOnFailed(e -> {
            setBusy(false);
            Throwable ex = submitTask.getException();
            AlertNotificationService.getInstance().show(CONNECTION,
                NotificationType.ERROR,
                "Failed to establish connection: " + (ex != null ? ex.getMessage() : "Unknown error"),
                ex
            );
        });

        Thread thread = new Thread(submitTask, "db-submit-thread");
        thread.setDaemon(true);
        thread.start();
    }

    private ConnectionConfig buildConnectionConfig() {
        boolean isUrl = urlRadio != null && urlRadio.isSelected();
        if (isUrl) {
            String url = connectionStringField != null ? connectionStringField.getText().trim() : "";
            if (url.isEmpty()) {
                AlertNotificationService.getInstance().show(CONNECTION, NotificationType.WARNING, "Please provide a valid connection string.");
                return null;
            }
            return new ConnectionConfig(url);
        } else {
            String host = (hostField != null && !hostField.getText().trim().isEmpty())
                    ? hostField.getText().trim()
                    : "localhost";

            int port;
            try {
                port = (portField != null && !portField.getText().trim().isEmpty())
                        ? Integer.parseInt(portField.getText().trim())
                        : (dbTypeComboBox != null && dbTypeComboBox.getValue() != null ? dbTypeComboBox.getValue().getDefaultPort() : 3306);
            } catch (NumberFormatException e) {
                AlertNotificationService.getInstance().show(CONNECTION, NotificationType.WARNING, "Port must be a valid numeric value.");
                return null;
            }

            String username = usernameField != null ? usernameField.getText().trim() : "";
            boolean isNoPassword = noPasswordCheckBox != null && noPasswordCheckBox.isSelected();
            String password = (isNoPassword || passwordField == null) ? "" : passwordField.getText();

            return new ConnectionConfig(host, port, "", username, !isNoPassword, password);
        }
    }

    private void setBusy(boolean busy) {
        if (testBtn != null) {
            testBtn.setDisable(busy);
            testBtn.setText(busy ? "Connecting..." : "Test Connection");
        }
        if (submitBtn != null) {
            submitBtn.setDisable(busy);
        }
        if (cancelBtn != null) {
            cancelBtn.setDisable(busy);
        }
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
