package com.sqlai.core.ui.components.tableview.factory;

import com.sqlai.core.ui.components.tableview.model.ColumnTypeCategory;
import com.sqlai.core.ui.components.tableview.model.DataColumn;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import org.kordamp.ikonli.javafx.FontIcon;

public final class TypeBadgeFactory {

    private TypeBadgeFactory() {
    }

    public static Node createHeaderGraphic(DataColumn column) {
        HBox box = new HBox(4);
        box.setAlignment(Pos.CENTER_LEFT);

        Label badge = new Label(getBadgeText(column.getTypeCategory()));
        badge.setStyle("-fx-font-size: 0.76em; -fx-font-weight: bold; -fx-text-fill: #0284c7; "
                + "-fx-background-color: #e0f2fe; -fx-padding: 1 3 1 3; -fx-background-radius: 3;");

        Label nameLabel = new Label(column.getName());
        nameLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 0.94em;");

        box.getChildren().addAll(badge, nameLabel);

        if (column.isPrimaryKey()) {
            FontIcon pkIcon = new FontIcon("fas-key");
            badge.fontProperty().addListener((obs, old, font) -> pkIcon.setIconSize((int) Math.round(font.getSize())));
            pkIcon.setIconColor(javafx.scene.paint.Color.web("#eab308"));
            box.getChildren().add(pkIcon);
        }

        return box;
    }

    private static String getBadgeText(ColumnTypeCategory category) {
        return switch (category) {
            case NUMBER -> "0-9";
            case TEXT -> "A-Z";
            case DATE_TIME -> "DATE";
            case BOOLEAN -> "T/F";
            case BINARY -> "BIN";
            case OTHER -> "...";
        };
    }
}

