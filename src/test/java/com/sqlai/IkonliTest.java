package com.sqlai;

import org.junit.jupiter.api.Test;
import org.kordamp.ikonli.javafx.FontIcon;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Paint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class IkonliTest {

    @Test
    void testIconLiterals() throws Exception {
        String[] literals = {
            "fas-chevron-down",
            "fas-chevron-right",
            "fas-sync-alt",
            "fas-file-medical",
            "fas-folder-plus",
            "fas-folder",
            "fas-folder-open",
            "fas-file-code",
            "fas-file-alt",
            "fas-database",
            "fas-layer-group",
            "fas-table",
            "fas-eye",
            "fas-columns",
            "fas-key",
            "fas-circle",
            "fas-link",
            "fas-external-link-alt",
            "fas-bolt",
            "fas-shield-alt",
            "fas-check-circle",
            "fas-spinner",
            "fas-minus",
            "fas-exclamation-triangle",
            "fas-user",
            "fas-network-wired",
            "fas-plus",
            "fas-ellipsis-v",
            "fas-search",
            "fas-times",
            "fas-sign-in-alt"
        };

        for (String lit : literals) {
            FontIcon icon = new FontIcon(lit);
            assertNotNull(icon.getIconCode(), "Literal failed to resolve: " + lit);
        }

        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
        }

        TreeCell<String> treeCell = new TreeCell<>();
        HBox box = new HBox(6);
        FontIcon cellIcon = new FontIcon("fas-folder");
        cellIcon.setIconSize(12);
        cellIcon.setIconColor(Paint.valueOf("#d97706"));

        Label label = new Label("my-folder");
        label.setStyle("-fx-font-size: 12px; -fx-text-fill: #27272a; -fx-font-family: 'Segoe UI', system-ui, sans-serif;");
        box.getChildren().addAll(cellIcon, label);
        treeCell.setGraphic(box);

        Scene scene = new Scene(new StackPane(treeCell));
        treeCell.applyCss();

        assertEquals("Font Awesome 5 Free Solid", cellIcon.getFont().getFamily());
        assertEquals(Paint.valueOf("#d97706"), cellIcon.getIconColor());

        Button testBtn = new Button();
        FontIcon btnIcon = new FontIcon("fas-sync-alt");
        btnIcon.setIconSize(11);
        btnIcon.setIconColor(Paint.valueOf("#71717a"));
        testBtn.setGraphic(btnIcon);

        Scene btnScene = new Scene(new StackPane(testBtn));
        testBtn.applyCss();

        assertEquals("Font Awesome 5 Free Solid", btnIcon.getFont().getFamily());

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/sidebar/sidebar-view.fxml"));
        Parent sidebarRoot = loader.load();
        Scene sidebarScene = new Scene(sidebarRoot);
        sidebarRoot.applyCss();

        assertSidebarIconsFont(sidebarRoot);
    }

    private void assertSidebarIconsFont(Node node) {
        if (node instanceof FontIcon fIcon) {
            assertNotNull(fIcon.getIconCode());
            assertTrue(fIcon.getStyle().contains("Font Awesome 5 Free Solid"));
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                assertSidebarIconsFont(child);
            }
        }
    }
}
