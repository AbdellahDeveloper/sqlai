package com.sqlai.core.ui.controllers;

import java.util.function.IntConsumer;
import javafx.scene.Parent;
import javafx.scene.control.Menu;
import javafx.scene.input.KeyEvent;
import javafx.scene.text.Font;

final class WorkspaceZoom {
    private final Parent root;
    private final String initialStyle;
    private final IntConsumer changed;
    private int percent = 100;

    WorkspaceZoom(Parent root, IntConsumer changed) {
        this.root = root;
        initialStyle = root.getStyle();
        this.changed = changed;
    }

    void install(WorkspaceCommands commands, Menu menu) {
        commands.add(menu, "Zoom In", "Shortcut+Plus", () -> percent < 200, () -> adjust(10));
        commands.add(menu, "Zoom Out", "Shortcut+Minus", () -> percent > 60, () -> adjust(-10));
        commands.add(menu, "Reset Zoom", "Shortcut+0", () -> percent != 100, () -> adjust(0));
    }

    int percent() {
        return percent;
    }

    boolean handle(KeyEvent event) {
        if (!event.isShortcutDown() || event.isAltDown() || event.isConsumed()) return false;
        switch (event.getCode()) {
            case EQUALS, PLUS, ADD -> adjust(10);
            case MINUS, SUBTRACT -> adjust(-10);
            case DIGIT0, NUMPAD0 -> adjust(0);
            default -> { return false; }
        }
        event.consume();
        return true;
    }

    private void adjust(int delta) {
        int next = delta == 0 ? 100 : Math.clamp(percent + delta, 60, 200);
        if (next == percent) return;
        percent = next;
        double size = Font.getDefault().getSize() * percent / 100.0;
        root.setStyle(initialStyle + ";-fx-font-size: " + size + "px;");
        root.applyCss();
        root.requestLayout();
        changed.accept(percent);
    }
}
