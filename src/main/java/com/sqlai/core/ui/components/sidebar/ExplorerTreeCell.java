package com.sqlai.core.ui.components.sidebar;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TreeCell;
import javafx.scene.layout.HBox;
import org.kordamp.ikonli.javafx.FontIcon;

abstract class ExplorerTreeCell<T> extends TreeCell<T> {
    protected final FontIcon icon = new FontIcon("fas-file");
    protected final Label nameLabel = new Label();
    protected final HBox container = new HBox(icon, nameLabel);

    ExplorerTreeCell() {
        container.setAlignment(Pos.CENTER_LEFT);
        nameLabel.textFillProperty().bind(textFillProperty());
        fontProperty().addListener((obs, old, font) -> resizeContent());
        resizeContent();
    }

    protected final void resizeContent() {
        double size = getFont().getSize();
        icon.setIconSize((int) Math.round(size * ("fas-circle".equals(icon.getIconLiteral()) ? 0.65 : 1)));
        container.setSpacing(Math.round(size * 0.45));
    }
}
