package com.sqlai.core.ui.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCombination;

final class WorkspaceCommands {
    private record Command(MenuItem item, BooleanSupplier available, Runnable action) {
        void refresh() {
            item.setDisable(!available.getAsBoolean());
        }

        void execute() {
            if (available.getAsBoolean()) action.run();
        }
    }

    private final List<Command> commands = new ArrayList<>();

    MenuItem add(Menu menu, String name, String keys, BooleanSupplier available, Runnable action) {
        var item = new MenuItem(name);
        menu.getItems().add(item);
        bind(item, keys, available, action);
        return item;
    }

    void bind(MenuItem item, String keys, BooleanSupplier available, Runnable action) {
        var command = new Command(item, available, action);
        if (keys != null) item.setAccelerator(KeyCombination.keyCombination(keys));
        item.setOnAction(event -> command.execute());
        commands.add(command);
    }

    boolean dispatch(javafx.scene.input.KeyEvent event) {
        for (Command command : commands) {
            var keys = command.item().getAccelerator();
            if (keys != null && keys.match(event) && command.available().getAsBoolean()) {
                event.consume();
                command.action().run();
                return true;
            }
        }
        return false;
    }

    void refresh() {
        commands.forEach(Command::refresh);
    }
}
