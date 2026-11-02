package com.sqlai.core.ui.components.sidebar;

import java.util.function.BiConsumer;

import org.kordamp.ikonli.javafx.FontIcon;

import com.sqlai.core.db.model.ForeignKey;

import javafx.geometry.Pos;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Paint;

public class DatabaseTreeCell extends TreeCell<DatabaseTreeNode> {

    private final HBox container = new HBox(6);
    private final FontIcon icon = new FontIcon("fas-database");
    private final Label nameLabel = new Label();
    private final Label subtitleLabel = new Label();
    private final BiConsumer<String, String> columnNavigator;

    public DatabaseTreeCell() {
        this(null);
    }

    public DatabaseTreeCell(BiConsumer<String, String> columnNavigator) {
        this.columnNavigator = columnNavigator;
        container.setAlignment(Pos.CENTER_LEFT);
        icon.setIconSize(12);

        nameLabel.setStyle(
                "-fx-font-size: 12px; -fx-text-fill: #27272a; -fx-font-family: 'Segoe UI', system-ui, sans-serif;");
        subtitleLabel.setStyle(
                "-fx-font-size: 11px; -fx-text-fill: #71717a; -fx-font-family: 'Segoe UI', system-ui, sans-serif;");

        container.getChildren().addAll(icon, nameLabel, subtitleLabel);

        setOnContextMenuRequested(event -> {
            if (getTreeItem() != null && getTreeView() != null) {
                getTreeView().getSelectionModel().select(getTreeItem());
            }
        });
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

        if (item.type() == DatabaseTreeNode.NodeType.FOREIGN_KEY && item.payload() instanceof ForeignKey fk) {
            if (fk.referencedTable() != null && !fk.referencedTable().isBlank()
                    && fk.referencedColumn() != null && !fk.referencedColumn().isBlank()) {
                MenuItem goToReferencedItem = new MenuItem(
                        "Go to " + fk.referencedTable() + "." + fk.referencedColumn());
                FontIcon linkIcon = new FontIcon("fas-external-link-alt");
                linkIcon.setIconSize(11);
                linkIcon.setIconColor(Paint.valueOf("#2563eb"));
                goToReferencedItem.setGraphic(linkIcon);
                goToReferencedItem.setStyle("-fx-font-weight: bold;");
                goToReferencedItem.setOnAction(e -> {
                    if (columnNavigator != null) {
                        columnNavigator.accept(fk.referencedTable(), fk.referencedColumn());
                    }
                });
                menu.getItems().add(goToReferencedItem);
            }

            if (fk.column() != null && !fk.column().isBlank()) {
                MenuItem goToSourceItem = new MenuItem("Go to " + fk.column());
                FontIcon colIcon = new FontIcon("fas-columns");
                colIcon.setIconSize(11);
                colIcon.setIconColor(Paint.valueOf("#0284c7"));
                goToSourceItem.setGraphic(colIcon);
                goToSourceItem.setOnAction(e -> {
                    if (columnNavigator != null) {
                        String currentTable = findParentTableName(getTreeItem());
                        if (currentTable != null) {
                            columnNavigator.accept(currentTable, fk.column());
                        }
                    }
                });
                menu.getItems().add(goToSourceItem);
            }

            menu.getItems().add(new SeparatorMenuItem());

            MenuItem copyRef = new MenuItem("Copy Reference");
            copyRef.setOnAction(e -> {
                ClipboardContent content = new ClipboardContent();
                content.putString(fk.referencedTable() + "." + fk.referencedColumn());
                Clipboard.getSystemClipboard().setContent(content);
            });
            menu.getItems().add(copyRef);
        }

        if (item.type() == DatabaseTreeNode.NodeType.INBOUND_FOREIGN_KEY && item.payload() instanceof ForeignKey fk) {
            if (fk.referencedTable() != null && !fk.referencedTable().isBlank()
                    && fk.column() != null && !fk.column().isBlank()) {
                MenuItem goToItem = new MenuItem("Go to " + fk.referencedTable() + "." + fk.column());
                FontIcon linkIcon = new FontIcon("fas-external-link-alt");
                linkIcon.setIconSize(11);
                linkIcon.setIconColor(Paint.valueOf("#10b981"));
                goToItem.setGraphic(linkIcon);
                goToItem.setStyle("-fx-font-weight: bold;");
                goToItem.setOnAction(e -> {
                    if (columnNavigator != null) {
                        columnNavigator.accept(fk.referencedTable(), fk.column());
                    }
                });
                menu.getItems().add(goToItem);
            }

            menu.getItems().add(new SeparatorMenuItem());

            MenuItem copyRef = new MenuItem("Copy Reference");
            copyRef.setOnAction(e -> {
                ClipboardContent content = new ClipboardContent();
                content.putString(fk.referencedTable() + "." + fk.column() + " -> " + fk.referencedColumn());
                Clipboard.getSystemClipboard().setContent(content);
            });
            menu.getItems().add(copyRef);
        }

        boolean isColumn = item.type() == DatabaseTreeNode.NodeType.COLUMN
                || item.type() == DatabaseTreeNode.NodeType.COLUMN_PK
                || item.type() == DatabaseTreeNode.NodeType.COLUMN_FK
                || item.type() == DatabaseTreeNode.NodeType.COLUMN_PK_FK;

        if (isColumn) {
            if (item.payload() instanceof ForeignKey fk) {
                MenuItem goToReferencedItem = new MenuItem(
                        "Go to " + fk.referencedTable() + "." + fk.referencedColumn());
                FontIcon linkIcon = new FontIcon("fas-external-link-alt");
                linkIcon.setIconSize(11);
                linkIcon.setIconColor(Paint.valueOf("#2563eb"));
                goToReferencedItem.setGraphic(linkIcon);
                goToReferencedItem.setStyle("-fx-font-weight: bold;");
                goToReferencedItem.setOnAction(e -> {
                    if (columnNavigator != null) {
                        columnNavigator.accept(fk.referencedTable(), fk.referencedColumn());
                    }
                });
                menu.getItems().add(goToReferencedItem);
                menu.getItems().add(new SeparatorMenuItem());
            }

            MenuItem copyColName = new MenuItem("Copy Column Name");
            copyColName.setOnAction(e -> {
                ClipboardContent content = new ClipboardContent();
                content.putString(item.name());
                Clipboard.getSystemClipboard().setContent(content);
            });
            menu.getItems().add(copyColName);

            String table = findParentTableName(getTreeItem());
            if (table != null) {
                String schema = findParentSchemaName(getTreeItem());
                String qualified = (schema != null ? schema + "." : "") + table + "." + item.name();
                MenuItem copyQualName = new MenuItem("Copy Qualified Name");
                copyQualName.setOnAction(e -> {
                    ClipboardContent content = new ClipboardContent();
                    content.putString(qualified);
                    Clipboard.getSystemClipboard().setContent(content);
                });
                menu.getItems().add(copyQualName);
            }
        }

        if (item.type() == DatabaseTreeNode.NodeType.TABLE) {
            String schema = findParentSchemaName(getTreeItem());
            if (schema != null) {
                MenuItem copyQualName = new MenuItem("Copy Qualified Name");
                copyQualName.setOnAction(e -> {
                    ClipboardContent content = new ClipboardContent();
                    content.putString(schema + "." + item.name());
                    Clipboard.getSystemClipboard().setContent(content);
                });
                menu.getItems().add(copyQualName);
            }
        }

        if (!isColumn) {
            MenuItem copyNameItem = new MenuItem("Copy Name");
            copyNameItem.setOnAction(e -> {
                ClipboardContent content = new ClipboardContent();
                content.putString(item.name());
                Clipboard.getSystemClipboard().setContent(content);
            });
            menu.getItems().add(copyNameItem);
        }

        if (getTreeItem() instanceof LazyDatabaseTreeItem lazyItem) {
            MenuItem refreshItem = new MenuItem("Refresh");
            refreshItem.setOnAction(e -> lazyItem.refresh());
            menu.getItems().add(refreshItem);
        }

        setContextMenu(menu);
    }

    private String findParentTableName(TreeItem<DatabaseTreeNode> item) {
        TreeItem<DatabaseTreeNode> curr = item;
        while (curr != null) {
            if (curr.getValue() != null && curr.getValue().type() == DatabaseTreeNode.NodeType.TABLE) {
                return curr.getValue().name();
            }
            curr = curr.getParent();
        }
        return null;
    }

    private String findParentSchemaName(TreeItem<DatabaseTreeNode> item) {
        TreeItem<DatabaseTreeNode> curr = item;
        while (curr != null) {
            if (curr.getValue() != null && curr.getValue().type() == DatabaseTreeNode.NodeType.SCHEMA) {
                return curr.getValue().name();
            }
            curr = curr.getParent();
        }
        return null;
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
            case COLUMN_FK -> setIcon("fas-link", "#0284c7");
            case COLUMN_PK_FK -> setIcon("fas-key", "#059669");
            case COLUMN -> setIcon("fas-circle", "#64748b", 8);
            case FKS_FOLDER -> setIcon("fas-link", "#ea580c");
            case FOREIGN_KEY -> setIcon("fas-external-link-alt", "#ea580c");
            case REFERENCES_FOLDER -> setIcon("fas-sign-in-alt", "#10b981");
            case INBOUND_FOREIGN_KEY -> setIcon("fas-sign-in-alt", "#10b981");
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
