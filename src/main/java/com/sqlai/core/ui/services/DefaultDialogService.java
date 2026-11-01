package com.sqlai.core.ui.services;

import java.util.Optional;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

public class DefaultDialogService implements IDialogService {

    private static final DefaultDialogService INSTANCE = new DefaultDialogService();

    public static DefaultDialogService getInstance() {
        return INSTANCE;
    }

    @Override
    public boolean showConfirmation(Window owner, String title, String header, String message) {
        return showConfirmation(owner, title, header, message, "OK", "Cancel");
    }

    @Override
    public boolean showConfirmation(Window owner, String title, String header, String message, String confirmButtonText, String cancelButtonText) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(message);

        ButtonType confirmButton = new ButtonType(confirmButtonText, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelButton = new ButtonType(cancelButtonText, ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(confirmButton, cancelButton);

        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == confirmButton;
    }
}
