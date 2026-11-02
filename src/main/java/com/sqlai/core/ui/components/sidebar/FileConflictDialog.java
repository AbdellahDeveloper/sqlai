package com.sqlai.core.ui.components.sidebar;

import java.io.File;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import org.kordamp.ikonli.javafx.FontIcon;

public class FileConflictDialog {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static ConflictChoice show(File source, File destination, boolean isMultiple) {
        if (Platform.isFxApplicationThread()) {
            return showDialog(source, destination, isMultiple);
        }
        CompletableFuture<ConflictChoice> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                future.complete(showDialog(source, destination, isMultiple));
            } catch (Exception e) {
                future.complete(new ConflictChoice(ConflictResolution.CANCEL, false));
            }
        });
        try {
            return future.get();
        } catch (Exception e) {
            return new ConflictChoice(ConflictResolution.CANCEL, false);
        }
    }

    private static ConflictChoice showDialog(File source, File destination, boolean isMultiple) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("File Conflict");
        dialog.setHeaderText(null);

        VBox content = new VBox(12);
        content.setPadding(new Insets(12, 16, 12, 16));
        content.setPrefWidth(480);

        HBox titleBox = new HBox(8);
        titleBox.setAlignment(Pos.CENTER_LEFT);
        FontIcon warnIcon = new FontIcon("fas-exclamation-triangle");
        warnIcon.setIconSize(16);
        warnIcon.setIconColor(Paint.valueOf("#f59e0b"));

        Label titleLabel = new Label("The destination already has a file named '" + destination.getName() + "'");
        titleLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #18181b;");
        titleBox.getChildren().addAll(warnIcon, titleLabel);

        Label subtextLabel = new Label("Which file do you want to keep?");
        subtextLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #71717a;");

        HBox cardsBox = new HBox(12);
        VBox sourceCard = createFileCard("Incoming file (Source)", source, "#2563eb");
        VBox destCard = createFileCard("Existing file (Destination)", destination, "#71717a");
        HBox.setHgrow(sourceCard, Priority.ALWAYS);
        HBox.setHgrow(destCard, Priority.ALWAYS);
        cardsBox.getChildren().addAll(sourceCard, destCard);

        CheckBox applyToAllCheck = new CheckBox("Do this for all conflicts");
        applyToAllCheck.setStyle("-fx-font-size: 11px; -fx-text-fill: #3f3f46;");

        content.getChildren().addAll(titleBox, subtextLabel, cardsBox, applyToAllCheck);
        dialog.getDialogPane().setContent(content);

        ButtonType replaceBtn = new ButtonType("Replace", ButtonBar.ButtonData.OK_DONE);
        ButtonType keepBothBtn = new ButtonType("Keep Both", ButtonBar.ButtonData.OTHER);
        ButtonType skipBtn = new ButtonType("Skip", ButtonBar.ButtonData.OTHER);
        ButtonType cancelBtn = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);

        dialog.getDialogPane().getButtonTypes().setAll(replaceBtn, keepBothBtn, skipBtn, cancelBtn);

        var result = dialog.showAndWait();
        boolean applyToAll = applyToAllCheck.isSelected();

        if (result.isEmpty() || result.get() == cancelBtn) {
            return new ConflictChoice(ConflictResolution.CANCEL, applyToAll);
        } else if (result.get() == replaceBtn) {
            return new ConflictChoice(ConflictResolution.REPLACE, applyToAll);
        } else if (result.get() == keepBothBtn) {
            return new ConflictChoice(ConflictResolution.KEEP_BOTH, applyToAll);
        } else if (result.get() == skipBtn) {
            return new ConflictChoice(ConflictResolution.SKIP, applyToAll);
        }
        return new ConflictChoice(ConflictResolution.CANCEL, false);
    }

    private static VBox createFileCard(String title, File file, String headerColor) {
        VBox card = new VBox(6);
        card.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 4; -fx-background-radius: 4; -fx-padding: 8;");

        Label cardHeader = new Label(title);
        cardHeader.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + headerColor + ";");

        GridPane grid = new GridPane();
        grid.setHgap(6);
        grid.setVgap(4);

        Label sizeKey = new Label("Size:");
        sizeKey.setStyle("-fx-font-size: 11px; -fx-text-fill: #71717a;");
        Label sizeVal = new Label(file != null && file.exists() ? formatFileSize(file.length()) : "Unknown");
        sizeVal.setStyle("-fx-font-size: 11px; -fx-text-fill: #18181b;");

        Label modKey = new Label("Modified:");
        modKey.setStyle("-fx-font-size: 11px; -fx-text-fill: #71717a;");
        String modDate = (file != null && file.exists())
                ? DATE_FORMATTER.format(Instant.ofEpochMilli(file.lastModified()).atZone(ZoneId.systemDefault()))
                : "Unknown";
        Label modVal = new Label(modDate);
        modVal.setStyle("-fx-font-size: 11px; -fx-text-fill: #18181b;");

        Label pathKey = new Label("Folder:");
        pathKey.setStyle("-fx-font-size: 11px; -fx-text-fill: #71717a;");
        Label pathVal = new Label(file != null && file.getParentFile() != null ? file.getParentFile().getName() : "");
        pathVal.setStyle("-fx-font-size: 11px; -fx-text-fill: #18181b;");

        grid.addRow(0, sizeKey, sizeVal);
        grid.addRow(1, modKey, modVal);
        grid.addRow(2, pathKey, pathVal);

        card.getChildren().addAll(cardHeader, grid);
        return card;
    }

    private static String formatFileSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        char pre = "KMGTPE".charAt(exp - 1);
        DecimalFormat df = new DecimalFormat("#.##");
        return df.format(bytes / Math.pow(1024, exp)) + " " + pre + "B";
    }
}

