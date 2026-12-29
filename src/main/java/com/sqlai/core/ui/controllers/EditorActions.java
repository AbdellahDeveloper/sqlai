package com.sqlai.core.ui.controllers;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.ui.services.AlertNotificationService;
import com.sqlai.core.ui.services.NotificationType;
import eu.mihosoft.monacofx.MonacoFX;
import java.util.List;
import javafx.scene.control.Menu;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import netscape.javascript.JSObject;

final class EditorActions {
    private final TabPane tabs;
    private final EditorPreferences preferences = new EditorPreferences();

    EditorActions(TabPane tabs) {
        this.tabs = tabs;
    }

    void install(WorkspaceCommands commands, Menu menu, java.util.function.Supplier<DatabaseProvider> provider) {
        action(commands, menu, "Undo", "Shortcut+Z", "undo");
        action(commands, menu, "Redo", "Shortcut+Shift+Z", "redo");
        commands.add(menu, "Cut", "Shortcut+X", this::hasSelection, () -> copy(true));
        commands.add(menu, "Copy", "Shortcut+C", this::hasSelection, () -> copy(false));
        commands.add(menu, "Paste", "Shortcut+V", this::ready, () -> {
            String text = Clipboard.getSystemClipboard().getString();
            if (text != null) replace(text, false);
        });
        commands.add(menu, "Delete", null, this::hasSelection, () -> replace("", false));
        action(commands, menu, "Find", "Shortcut+F", "actions.find");
        action(commands, menu, "Find and Replace", "Shortcut+H", "editor.action.startFindReplaceAction");
        commands.add(menu, "Format SQL", "Shortcut+Shift+F", this::ready, () -> format(provider.get()));
        action(commands, menu, "Toggle Comment", "Shortcut+Slash", "editor.action.commentLine");
        action(commands, menu, "Duplicate Line", "Shortcut+D", "editor.action.copyLinesDownAction");
        commands.add(menu, "Preferences", "Shortcut+Comma", () -> true, () -> preferences.edit(this::refresh));
    }

    private void copy(boolean cut) {
        var content = new ClipboardContent();
        content.putString(selection());
        if (Clipboard.getSystemClipboard().setContent(content) && cut) replace("", false);
    }

    boolean hasSelection() {
        return ready() && Boolean.TRUE.equals(execute("!editorView.getSelection().isEmpty()"));
    }

    private void action(WorkspaceCommands commands, Menu menu, String name, String keys, String id) {
        commands.add(menu, name, keys, this::ready, () -> execute(
                "editorView.focus(); editorView.trigger('keyboard','" + id + "',null)"));
    }

    private MonacoFX current() {
        Tab tab = tabs.getSelectionModel().getSelectedItem();
        return tab != null && tab.getContent() instanceof MonacoFX editor ? editor : null;
    }

    boolean contains(javafx.scene.Node target) {
        var editor = current();
        for (var node = target; node != null; node = node.getParent()) {
            if (node == editor) return true;
        }
        return false;
    }

    boolean ready() {
        var editor = current();
        return editor != null && tabs.getScene() != null && tabs.isVisible() && editor.getProperties().containsKey(this);
    }

    void register(MonacoFX editor, Runnable refresh) {
        preferences.onReady(editor, () -> {
            editor.getProperties().put(this, true);
            var selected = new java.util.concurrent.atomic.AtomicBoolean();
            Runnable update = () -> {
                boolean value = current() == editor && hasSelection();
                if (selected.getAndSet(value) != value) refresh.run();
            };
            editor.addEventFilter(javafx.scene.input.KeyEvent.KEY_RELEASED, event -> update.run());
            editor.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED, event -> update.run());
            refresh.run();
        });
    }

    private void refresh() {
        for (Tab tab : tabs.getTabs()) {
            if (tab.getContent() instanceof MonacoFX editor && editor.getProperties().containsKey(this)) {
                preferences.apply(editor);
            } else if (tab.getContent() instanceof ScriptDiff diff) {
                diff.setFontSize(preferences.fontSize());
            }
        }
    }

    void setZoom(int percent) {
        preferences.setZoom(percent);
        refresh();
    }

    ScriptDiff comparison(com.sqlai.harness.tools.ScriptReview.Change change) {
        var diff = new ScriptDiff(change);
        diff.setFontSize(preferences.fontSize());
        return diff;
    }

    List<java.nio.file.Path> recent() {
        return preferences.recent();
    }

    void remember(java.nio.file.Path file) {
        preferences.remember(file);
    }

    private Object execute(String javascript) {
        return current().getWebEngine().executeScript(javascript);
    }

    String document() {
        return (String) execute("editorView.getValue()");
    }

    String selection() {
        return (String) execute("editorView.getModel().getValueInRange(editorView.getSelection())");
    }

    String sql() {
        if (!ready()) return "";
        String selected = selection();
        return selected.isBlank() ? (String) execute("editorView.getValue()") : selected;
    }

    void replace(String text, boolean whole) {
        JSObject apply = (JSObject) execute("""
                (function(text, whole) {
                    const range = whole ? editorView.getModel().getFullModelRange() : editorView.getSelection();
                    editorView.pushUndoStop();
                    editorView.executeEdits('sqlai', [{range: range, text: text}]);
                    editorView.pushUndoStop();
                    editorView.focus();
                })
                """);
        apply.call("call", null, text, whole);
    }

    private void format(DatabaseProvider provider) {
        try {
            String sql = sql();
            if (sql.isBlank()) return;
            replace(provider == null ? com.github.vertical_blank.sqlformatter.SqlFormatter.format(sql)
                    : provider.formatSql(sql), selection().isBlank());
        } catch (RuntimeException ex) {
            AlertNotificationService.getInstance().show(NotificationType.ERROR, "Unable to format this SQL", ex);
        }
    }
}
