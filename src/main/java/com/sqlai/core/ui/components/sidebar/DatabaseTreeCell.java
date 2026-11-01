package com.sqlai.core.ui.components.sidebar;

import javafx.geometry.Pos;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TreeCell;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Paint;
import org.kordamp.ikonli.javafx.FontIcon;

public class DatabaseTreeCell extends TreeCell<DatabaseTreeNode> {

    private final HBox container = new HBox(6);
    private final FontIcon icon = new FontIcon("fas-database");
    private final Label nameLabel = new Label();
    private final Label subtitleLabel = new Label();

    public DatabaseTreeCell() {
        container.setAlignment(Pos.CENTER_LEFT);
        icon.setIconSize(12);

        nameLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #27272a; -fx-font-family: 'Segoe UI', system-ui, sans-serif;");
        subtitleLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #71717a; -fx-font-family: 'Segoe UI', system-ui, sans-serif;");

        container.getChildren().addAll(icon, nameLabel, subtitleLabel);
    }

    @Override
    protected void updateItem(DatabaseTreeNode item, boolean empty) {
        super.updateItem(item, empty);

        if (empty || item == null) {
            setText(null);
            setGraphic(null);
            setContextMenu(null);
            return;
        }

        nameLabel.setText(item.name());
        if (item.subtitle() != null && !item.subtitle().isBlank()) {
            subtitleLabel.setText(item.subtitle());
            subtitleLabel.setVisible(true);
            subtitleLabel.setManaged(true);
        } else {
            subtitleLabel.setText("");
            subtitleLabel.setVisible(false);
            subtitleLabel.setManaged(false);
        }

        applyIcon(item.type());
        setGraphic(container);
        setText(null);

        setupContextMenu(item);
    }

    private void setupContextMenu(DatabaseTreeNode item) {
        ContextMenu menu = new ContextMenu();

        MenuItem copyNameItem = new MenuItem("Copy Name");
        copyNameItem.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(item.name());
            Clipboard.getSystemClipboard().setContent(content);
        });
        menu.getItems().add(copyNameItem);

        if (getTreeItem() instanceof LazyDatabaseTreeItem lazyItem) {
            MenuItem refreshItem = new MenuItem("Refresh");
            refreshItem.setOnAction(e -> lazyItem.refresh());
            menu.getItems().add(refreshItem);
        }

        setContextMenu(menu);
    }

    private void applyIcon(DatabaseTreeNode.NodeType type) {
        switch (type) {
            case DATABASE -> setIcon("fas-database", "#2563eb");
            case SCHEMA -> setIcon("fas-layer-group", "#4f46e5");
            case TABLES_FOLDER -> setIcon("fas-folder", "#d97706");
            case TABLE -> setIcon("fas-table", "#059669");
            case VIEWS_FOLDER -> setIcon("fas-folder", "#d97706");
            case VIEW -> setIcon("fas-eye", "#7c3aed");
            case COLUMNS_FOLDER -> setIcon("fas-columns", "#0284c7");
            case COLUMN_PK -> setIcon("fas-key", "#f59e0b");
            case COLUMN -> setIcon("fas-circle", "#64748b", 8);
            case FKS_FOLDER -> setIcon("fas-link", "#ea580c");
            case FOREIGN_KEY -> setIcon("fas-external-link-alt", "#ea580c");
            case INDEXES_FOLDER -> setIcon("fas-bolt", "#ca8a04");
            case INDEX -> setIcon("fas-bolt", "#ca8a04");
            case CONSTRAINTS_FOLDER -> setIcon("fas-shield-alt", "#dc2626");
            case CONSTRAINT -> setIcon("fas-check-circle", "#dc2626");
            case LOADING -> setIcon("fas-spinner", "#71717a");
            case EMPTY -> setIcon("fas-minus", "#a1a1aa");
            case ERROR -> setIcon("fas-exclamation-triangle", "#ef4444");
        }
    }

    private void setIcon(String literal, String color) {
        setIcon(literal, color, 12);
    }

    private void setIcon(String literal, String color, int size) {
        icon.setIconLiteral(literal);
        icon.setIconSize(size);
        icon.setIconColor(Paint.valueOf(color));
    }
}
