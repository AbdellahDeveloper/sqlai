package com.sqlai.core.ui.components.sidebar;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;

import javafx.application.Platform;
import javafx.scene.control.TreeItem;

public class LazyDatabaseTreeItem extends TreeItem<DatabaseTreeNode> {

    private boolean loaded = false;
    private final Callable<List<TreeItem<DatabaseTreeNode>>> childrenLoader;
    private final ExecutorService executor;

    public LazyDatabaseTreeItem(DatabaseTreeNode value, ExecutorService executor, Callable<List<TreeItem<DatabaseTreeNode>>> childrenLoader) {
        super(value);
        this.executor = executor;
        this.childrenLoader = childrenLoader;

        if (childrenLoader != null) {
            super.getChildren().add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.LOADING, "Loading...")));
            expandedProperty().addListener((obs, wasExpanded, isExpanded) -> {
                if (isExpanded && !loaded) {
                    loadChildren();
                }
            });
        }
    }

    public static LazyDatabaseTreeItem leaf(DatabaseTreeNode value) {
        return new LazyDatabaseTreeItem(value, null, null);
    }

    public synchronized void loadChildren() {
        if (childrenLoader == null) {
            return;
        }
        loaded = true;

        if (executor != null) {
            executor.submit(() -> {
                try {
                    List<TreeItem<DatabaseTreeNode>> items = childrenLoader.call();
                    Platform.runLater(() -> {
                        super.getChildren().setAll(items);
                        if (items.isEmpty()) {
                            super.getChildren().add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.EMPTY, "None")));
                        }
                    });
                } catch (Exception e) {
                    Platform.runLater(() -> {
                        super.getChildren().setAll(
                                new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Error: " + e.getMessage()))
                        );
                    });
                }
            });
        } else {
            try {
                List<TreeItem<DatabaseTreeNode>> items = childrenLoader.call();
                super.getChildren().setAll(items);
                if (items.isEmpty()) {
                    super.getChildren().add(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.EMPTY, "None")));
                }
            } catch (Exception e) {
                super.getChildren().setAll(
                        new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.ERROR, "Error: " + e.getMessage()))
                );
            }
        }
    }

    public void refresh() {
        if (childrenLoader == null) {
            return;
        }
        loaded = false;
        super.getChildren().setAll(new TreeItem<>(DatabaseTreeNode.of(DatabaseTreeNode.NodeType.LOADING, "Loading...")));
        if (isExpanded()) {
            loadChildren();
        }
    }

    @Override
    public boolean isLeaf() {
        return childrenLoader == null;
    }
}
