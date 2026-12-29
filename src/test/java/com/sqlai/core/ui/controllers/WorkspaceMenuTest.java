package com.sqlai.core.ui.controllers;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.BorderPane;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkspaceMenuTest {
    @Test
    void loadsMenusWithWorkspacePanels() throws Exception {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
        }
        var task = new FutureTask<Void>(() -> {
            var loader = new FXMLLoader(getClass().getResource("/fxml/workspace-view.fxml"));
            BorderPane root = loader.load();
            try (WorkspaceController workspace = loader.getController()) {
                var menus = ((MenuBar) root.getTop()).getMenus();
                assertEquals(List.of("File", "Edit", "View", "Query", "Database", "Help"),
                        menus.stream().map(Menu::getText).toList());
                assertNotNull(loader.getNamespace().get("agentViewController"));
                assertNotNull(loader.getNamespace().get("logTab"));
            }
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }
}
