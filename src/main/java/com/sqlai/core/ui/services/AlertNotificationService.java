package com.sqlai.core.ui.services;

import java.io.PrintWriter;
import java.io.StringWriter;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;

public final class AlertNotificationService implements INotificationService {

    private static class Holder {
        private static final AlertNotificationService INSTANCE = new AlertNotificationService();
    }

    private AlertNotificationService() {
    }

    public static AlertNotificationService getInstance() {
        return Holder.INSTANCE;
    }

    @Override
    public void show(NotificationType type, String message) {
        show(type, message, null);
    }

    @Override
    public void show(NotificationType type, String message, Throwable throwable) {
        runOnFxThread(() -> {
            AlertType alertType = mapAlertType(type);
            Alert alert = new Alert(alertType);
            alert.setTitle(resolveTitle(type));
            alert.setHeaderText(null);
            alert.setContentText(message);

            if (throwable != null) {
                StringWriter sw = new StringWriter();
                PrintWriter pw = new PrintWriter(sw);
                throwable.printStackTrace(pw);
                String stackTrace = sw.toString();

                Label label = new Label("Exception stacktrace:");

                TextArea textArea = new TextArea(stackTrace);
                textArea.setEditable(false);
                textArea.setWrapText(true);
                textArea.setMaxWidth(Double.MAX_VALUE);
                textArea.setMaxHeight(Double.MAX_VALUE);
                GridPane.setVgrow(textArea, Priority.ALWAYS);
                GridPane.setHgrow(textArea, Priority.ALWAYS);

                GridPane expContent = new GridPane();
                expContent.setMaxWidth(Double.MAX_VALUE);
                expContent.add(label, 0, 0);
                expContent.add(textArea, 0, 1);

                alert.getDialogPane().setExpandableContent(expContent);
            }

            alert.showAndWait();
        });
    }

    private AlertType mapAlertType(NotificationType type) {
        if (type == null) return AlertType.INFORMATION;
        return switch (type) {
            case SUCCESS, INFO -> AlertType.INFORMATION;
            case WARNING -> AlertType.WARNING;
            case ERROR -> AlertType.ERROR;
        };
    }

    private String resolveTitle(NotificationType type) {
        if (type == null) return "Notification";
        return switch (type) {
            case SUCCESS -> "Success";
            case WARNING -> "Warning";
            case ERROR -> "Error";
            case INFO -> "Information";
        };
    }

    private void runOnFxThread(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }
}
