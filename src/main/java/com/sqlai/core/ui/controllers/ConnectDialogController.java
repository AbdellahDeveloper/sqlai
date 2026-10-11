package com.sqlai.core.ui.controllers;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sqlai.core.ui.constants.UiConstants;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.stage.Stage;

public class ConnectDialogController {

    @FXML
    private ComboBox<String> dbTypeComboBox;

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
            dbTypeComboBox.getItems().setAll("MySQL", "PostgreSQL");
            dbTypeComboBox.setValue("MySQL");

            dbTypeComboBox.valueProperty().addListener((obs, oldVal, newVal) -> {
                boolean isPg = "PostgreSQL".equalsIgnoreCase(newVal);
                if (isPg) {
                    if (portField != null && (portField.getText().isEmpty() || "3306".equals(portField.getText().trim()))) {
                        portField.setText("5432");
                    }
                    if (usernameField != null && ("root".equals(usernameField.getText().trim()) || usernameField.getText().isEmpty())) {
                        usernameField.setText("postgres");
                    }
                } else {
                    if (portField != null && (portField.getText().isEmpty() || "5432".equals(portField.getText().trim()))) {
                        portField.setText("3306");
                    }
                    if (usernameField != null && ("postgres".equals(usernameField.getText().trim()) || usernameField.getText().isEmpty())) {
                        usernameField.setText("root");
                    }
                }
                syncConnectionStringFromHostAndPort();
            });
        }

        if (connectByGroup != null) {
            connectByGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
                boolean isUrl = urlRadio != null && urlRadio.isSelected();
                if (connectionStringField != null) {
                    connectionStringField.setDisable(!isUrl);
                    if (isUrl && connectionStringField.getText().trim().isEmpty()) {
                        syncConnectionStringFromHostAndPort();
                    }
                }
                if (hostField != null) {
                    hostField.setDisable(isUrl);
                }
                if (portField != null) {
                    portField.setDisable(isUrl);
                }
            });
        }

        if (hostField != null) {
            hostField.textProperty().addListener((obs, o, n) -> {
                if (hostRadio != null && hostRadio.isSelected()) {
                    syncConnectionStringFromHostAndPort();
                }
            });
        }

        if (portField != null) {
            portField.textProperty().addListener((obs, o, n) -> {
                if (hostRadio != null && hostRadio.isSelected()) {
                    syncConnectionStringFromHostAndPort();
                }
            });
        }

        if (noPasswordCheckBox != null) {
            noPasswordCheckBox.selectedProperty().addListener((obs, oldVal, isNoPassword) -> {
                if (passwordField != null) {
                    passwordField.setDisable(isNoPassword);
                    if (isNoPassword) {
                        passwordField.clear();
                    }
                }
            });
        }

        syncConnectionStringFromHostAndPort();
    }

    private void syncConnectionStringFromHostAndPort() {
        if (connectionStringField == null) return;
        String dbType = dbTypeComboBox != null && dbTypeComboBox.getValue() != null ? dbTypeComboBox.getValue() : "MySQL";
        String protocol = "PostgreSQL".equalsIgnoreCase(dbType) ? "postgresql" : "mysql";
        String host = hostField != null && !hostField.getText().trim().isEmpty() ? hostField.getText().trim() : "localhost";
        String port = portField != null && !portField.getText().trim().isEmpty() ? portField.getText().trim() : ("postgresql".equals(protocol) ? "5432" : "3306");
        connectionStringField.setText("jdbc:" + protocol + "://" + host + ":" + port + "/");
    }

    public void setParentController(ConnectionController parentController, Stage parentStage) {
        this.parentController = parentController;
        this.parentStage = parentStage;
    }

    @FXML
    private void handleTestConnection(ActionEvent event) {
        ResolvedHostPort resolved = getResolvedHostPort();
        if (resolved == null) {
            return;
        }

        if (testBtn != null) {
            testBtn.setDisable(true);
        }

        new Thread(() -> {
            boolean reachable = false;
            String errorMsg = null;
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(resolved.host, resolved.port), 2500);
                reachable = true;
            } catch (Exception ex) {
                errorMsg = ex.getMessage() != null ? ex.getMessage() : "Connection refused";
            }

            final boolean success = reachable;
            final String finalErrorMsg = errorMsg;

            Platform.runLater(() -> {
                if (testBtn != null) {
                    testBtn.setDisable(false);
                }
                if (success) {
                    showAlert(AlertType.INFORMATION, "Connection Test", "Connection Successful",
                            "Connected to " + resolved.host + ":" + resolved.port);
                } else {
                    showAlert(AlertType.ERROR, "Connection Test", "Connection Failed",
                            "Connection refused: " + finalErrorMsg);
                }
            });
        }).start();
    }

    @FXML
    private void handleSubmit(ActionEvent event) {
        ResolvedHostPort resolved = getResolvedHostPort();
        if (resolved == null) {
            return;
        }

        String username = usernameField != null ? usernameField.getText().trim() : "";
        if (username.isEmpty()) {
            showAlert(AlertType.WARNING, "Validation Error", "Missing Username", "Please enter a username.");
            return;
        }

        String dbType = dbTypeComboBox != null && dbTypeComboBox.getValue() != null ? dbTypeComboBox.getValue() : "MySQL";
        String name = dbType + " (" + resolved.host + ")";

        if (parentController != null) {
            parentController.addProjectCard(name, username, resolved.host + ":" + resolved.port, dbType);
        }

        closeDialog();

        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/workspace-view.fxml"));
            Parent root = loader.load();

            Stage workspaceStage = new Stage();
            workspaceStage.setTitle(UiConstants.APP_TITLE + " Workspace");
            workspaceStage.setScene(new Scene(root, UiConstants.DEFAULT_SCENE_WIDTH, UiConstants.DEFAULT_SCENE_HEIGHT));
            workspaceStage.setMaximized(true);
            workspaceStage.show();

            if (parentStage != null) {
                parentStage.close();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void handleCancel(ActionEvent event) {
        closeDialog();
    }

    private void closeDialog() {
        if (cancelBtn != null && cancelBtn.getScene() != null && cancelBtn.getScene().getWindow() != null) {
            ((Stage) cancelBtn.getScene().getWindow()).close();
        }
    }

    private ResolvedHostPort getResolvedHostPort() {
        boolean isUrl = urlRadio != null && urlRadio.isSelected();
        if (isUrl) {
            String url = connectionStringField != null ? connectionStringField.getText().trim() : "";
            if (url.isEmpty()) {
                showAlert(AlertType.WARNING, "Validation Error", "Missing Connection String", "Connection string cannot be empty.");
                return null;
            }
            Pattern pattern = Pattern.compile("(?://)?([^:/\\s]+)(?::(\\d+))?");
            Matcher matcher = pattern.matcher(url.replaceFirst("^jdbc:[a-zA-Z0-9]+://", ""));
            if (matcher.find()) {
                String host = matcher.group(1);
                String portStr = matcher.group(2);
                int port = 3306;
                String dbType = dbTypeComboBox != null && dbTypeComboBox.getValue() != null ? dbTypeComboBox.getValue() : "MySQL";
                if ("PostgreSQL".equalsIgnoreCase(dbType)) {
                    port = 5432;
                }
                if (portStr != null && !portStr.isEmpty()) {
                    try {
                        port = Integer.parseInt(portStr);
                    } catch (NumberFormatException ignored) {}
                }
                return new ResolvedHostPort(host, port);
            } else {
                showAlert(AlertType.ERROR, "Validation Error", "Invalid Connection String", "Could not parse host/port from connection string.");
                return null;
            }
        } else {
            String host = hostField != null ? hostField.getText().trim() : "";
            String portStr = portField != null ? portField.getText().trim() : "";
            if (host.isEmpty()) {
                showAlert(AlertType.WARNING, "Validation Error", "Missing Host", "Server Host cannot be empty.");
                return null;
            }
            int port;
            try {
                port = Integer.parseInt(portStr);
                if (port <= 0 || port > 65535) {
                    showAlert(AlertType.WARNING, "Validation Error", "Invalid Port", "Port must be between 1 and 65535.");
                    return null;
                }
            } catch (NumberFormatException e) {
                showAlert(AlertType.WARNING, "Validation Error", "Invalid Port", "Port must be a valid number.");
                return null;
            }
            return new ResolvedHostPort(host, port);
        }
    }

    private void showAlert(AlertType type, String title, String header, String content) {
        Alert alert = new Alert(type);
        if (cancelBtn != null && cancelBtn.getScene() != null && cancelBtn.getScene().getWindow() != null) {
            alert.initOwner(cancelBtn.getScene().getWindow());
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.showAndWait();
    }

    private static class ResolvedHostPort {
        final String host;
        final int port;

        ResolvedHostPort(String host, int port) {
            this.host = host;
            this.port = port;
        }
    }
}
