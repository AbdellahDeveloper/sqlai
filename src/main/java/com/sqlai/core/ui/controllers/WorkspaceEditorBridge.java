package com.sqlai.core.ui.controllers;

import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import com.sqlai.core.ui.components.tableview.model.QueryResult;
import com.sqlai.harness.tools.EditorBridge;
import com.sqlai.harness.tools.ScriptReview;
import com.sqlai.harness.tools.ScriptReview.Change;
import java.nio.file.Path;

import eu.mihosoft.monacofx.MonacoFX;
import javafx.application.Platform;
import javafx.scene.control.TabPane;

record WorkspaceEditorBridge(TabPane tabs, Consumer<QueryResult> results,
                             Consumer<Path> refresh, ScriptReview review, Consumer<Path> open,
                             java.util.function.Predicate<Path> saving) implements EditorBridge {
    private <T> T onFx(Callable<T> action) {
        var task = new FutureTask<>(action);
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            Platform.runLater(task);
        }
        try {
            return task.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            task.cancel(false);
            throw new IllegalStateException("The active editor is unavailable", e);
        }
    }

    @Override
    public void preview(Change change) {
        open.accept(change.path());
    }

    @Override
    public void resolve(Change change, boolean accept) throws java.io.IOException {
        var path = change.path();
        var tab = tabs.getTabs().stream().filter(item -> path.equals(item.getUserData())).findFirst().orElse(null);
        if (accept && (saving.test(path) || tab != null && tab.getContent() instanceof MonacoFX fx
                && !sameText(fx.getEditor().getDocument().getText(), change.original()))) {
            throw new java.io.IOException("The editor has newer changes in " + change.name());
        }
        review.resolve(change, accept);
        if (accept) {
            scriptSaved(path.getParent());
        }
        if (tab != null && (tab.getContent() instanceof ScriptDiff || accept)) {
            boolean active = tabs.getSelectionModel().getSelectedItem() == tab;
            closeTab(tabs, tab);
            if (active && (accept || !change.created())) {
                open.accept(path);
            }
        }
    }

    static boolean sameText(String first, String second) {
        return first != null && second != null && first.replace("\r\n", "\n").equals(second.replace("\r\n", "\n"));
    }

    static void closeTab(TabPane tabs, javafx.scene.control.Tab tab) {
        tabs.getTabs().remove(tab);
        if (tab.getOnClosed() != null) {
            tab.getOnClosed().handle(new javafx.event.Event(javafx.scene.control.Tab.CLOSED_EVENT));
        }
    }

    private MonacoFX editor() {
        var tab = tabs.getSelectionModel().getSelectedItem();
        if (tab == null || !(tab.getContent() instanceof MonacoFX editor)) {
            throw new IllegalStateException("Select a SQL editor first");
        }
        return editor;
    }

    @Override
    public String getActiveFileName() {
        return onFx(() -> tabs.getSelectionModel().getSelectedItem().getText());
    }

    @Override
    public String getEditorText() {
        return onFx(() -> editor().getEditor().getDocument().getText());
    }

    @Override
    public String getSelectedText() {
        return onFx(() -> (String) editor().getWebEngine().executeScript(
                "editorView.getModel().getValueInRange(editorView.getSelection())"));
    }

    @Override
    public void insertSql(String sql) {
        onFx(() -> {
            var tab = tabs.getSelectionModel().getSelectedItem();
            if (tab == null || !(tab.getUserData() instanceof Path path)) {
                throw new IllegalStateException("Select a SQL script first");
            }
            var previous = review.find(path);
            String text = previous == null ? editor().getEditor().getDocument().getText() : previous.proposed();
            review.append(path, text, sql);
            return null;
        });
    }

    @Override
    public void scriptSaved(java.nio.file.Path directory) {
        Platform.runLater(() -> refresh.accept(directory));
    }

    @Override
    public void showResult(QueryResult result) {
        results.accept(result);
    }
}
