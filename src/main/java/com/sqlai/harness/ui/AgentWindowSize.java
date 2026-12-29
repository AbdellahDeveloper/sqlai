package com.sqlai.harness.ui;

import javafx.geometry.Rectangle2D;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.Region;
import javafx.stage.Screen;

record AgentWindowSize(double font, Rectangle2D bounds) {
    static AgentWindowSize from(Labeled owner) {
        var anchor = owner.localToScreen(owner.getBoundsInLocal());
        var screen = anchor == null ? Screen.getPrimary()
                : Screen.getScreensForRectangle(anchor.getMinX(), anchor.getMinY(), anchor.getWidth(), anchor.getHeight())
                        .stream().findFirst().orElse(Screen.getPrimary());
        return new AgentWindowSize(owner.getFont().getSize(), screen.getVisualBounds());
    }

    void apply(Region root, double width, double height) {
        root.setStyle("-fx-font-size: " + font + "px;");
        root.setPrefSize(Math.min(bounds.getWidth() * 0.94, width * font),
                Math.min(bounds.getHeight() * 0.88, height * font));
    }

    static <T> ListCell<T> wrap(ListView<T> list, ListCell<T> cell) {
        cell.setWrapText(true);
        cell.setMinWidth(0);
        cell.prefWidthProperty().bind(list.widthProperty().subtract(
                javafx.beans.binding.Bindings.createDoubleBinding(
                        () -> Math.ceil(cell.getFont().getSize() * 1.7) + 4, cell.fontProperty())));
        cell.setMaxWidth(Region.USE_PREF_SIZE);
        return cell;
    }
}
