package com.sqlai.core.ui.services;

import javafx.stage.Window;

public interface IDialogService {
    boolean showConfirmation(Window owner, String title, String header, String message);
    boolean showConfirmation(Window owner, String title, String header, String message, String confirmButtonText, String cancelButtonText);
}
