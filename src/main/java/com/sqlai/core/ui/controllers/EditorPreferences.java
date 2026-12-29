package com.sqlai.core.ui.controllers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.stream.Stream;
import eu.mihosoft.monacofx.MonacoFX;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.GridPane;
import javafx.util.Duration;

final class EditorPreferences {
    private final Preferences store = Preferences.userNodeForPackage(EditorPreferences.class);
    private String theme = store.get("theme", "Light");
    private int zoomPercent = 100;
    private int size = store.getInt("size", 14);

    List<Path> recent() {
        return java.util.stream.IntStream.range(0, 10).mapToObj(i -> store.get("recent" + i, ""))
                .filter(value -> !value.isBlank()).map(Path::of).filter(Files::isRegularFile).toList();
    }

    void remember(Path path) {
        if (path.toString().length() > Preferences.MAX_VALUE_LENGTH) return;
        var paths = Stream.concat(Stream.of(path), recent().stream()).distinct().limit(10).toList();
        for (int i = 0; i < 10; i++) {
            if (i < paths.size()) store.put("recent" + i, paths.get(i).toString());
            else store.remove("recent" + i);
        }
    }

    void edit(Runnable refresh) {
        var dialog = new Dialog<ButtonType>();
        dialog.setTitle("Editor Preferences");
        var options = new ComboBox<String>();
        options.getItems().setAll("Light", "Dark");
        options.setValue(theme);
        var font = new Spinner<Integer>(8, 48, size);
        var grid = new GridPane(12, 12);
        grid.addRow(0, new Label("Theme"), options);
        grid.addRow(1, new Label("Font size"), font);
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            theme = options.getValue();
            store.put("theme", theme);
            size = font.getValue();
            store.putInt("size", size);
            refresh.run();
        }
    }

    void setZoom(int percent) {
        zoomPercent = percent;
    }

    int fontSize() {
        return Math.max(6, Math.round(size * zoomPercent / 100f));
    }

    void apply(MonacoFX editor) {
        String id = theme.equals("Dark") ? "vs-dark" : "vs";
        editor.getWebEngine().executeScript("monaco.editor.setTheme('" + id
                + "'); editorView.updateOptions({fontSize:" + fontSize() + "}); editorView.layout()");
    }

    void onReady(MonacoFX editor, Runnable action) {
        var poll = new Timeline();
        poll.setCycleCount(150);
        poll.getKeyFrames().add(new KeyFrame(Duration.millis(100), event -> {
            if (Boolean.TRUE.equals(editor.getWebEngine().executeScript(
                    "typeof editorView !== 'undefined' && !!editorView && !!editorView.getModel()"))) {
                poll.stop();
                apply(editor);
                action.run();
            }
        }));
        poll.play();
    }
}
