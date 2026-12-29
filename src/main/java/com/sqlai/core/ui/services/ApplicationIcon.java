package com.sqlai.core.ui.services;

import java.util.List;
import java.util.stream.Stream;
import javafx.collections.ListChangeListener;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.Window;

public final class ApplicationIcon {
    private static final List<Image> ICONS = Stream.of(16, 24, 32, 48, 64, 128, 256)
            .map(size -> ApplicationIcon.class.getResource("/icons/sqlai-" + size + ".png"))
            .map(url -> new Image(url.toExternalForm()))
            .toList();

    private ApplicationIcon() {}

    public static void install(Stage primary) {
        apply(primary);
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(ApplicationIcon::apply);
            }
        });
    }

    private static void apply(Window window) {
        if (window instanceof Stage stage && stage.getIcons().isEmpty()) {
            stage.getIcons().setAll(ICONS);
        }
    }
}
