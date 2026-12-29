package com.sqlai.core.ui.components;

import com.sqlai.core.logging.LogCategory;
import com.sqlai.core.logging.LogEntry;
import com.sqlai.core.logging.Logger.Level;
import com.sqlai.core.logging.LogStore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import org.kordamp.ikonli.javafx.FontIcon;

public final class LogView extends BorderPane {
    private final LogStore store = LogStore.session();
    private final ListView<LogEntry> list = new ListView<>();
    private final Consumer<String> clipboard;
    private final TextField search = new TextField();
    private final ComboBox<LogCategory> category = filter("All categories", LogCategory.values());
    private final ComboBox<Level> level = filter("All levels", Level.values());
    private final Label count = new Label();
    private final javafx.collections.ObservableList<LogEntry> entries = FXCollections.observableArrayList();
    private final FilteredList<LogEntry> filtered = new FilteredList<>(entries);
    private final AtomicBoolean scheduled = new AtomicBoolean();
    private final javafx.beans.value.ObservableValue<Boolean> active = sceneProperty()
            .flatMap(scene -> scene.windowProperty().flatMap(javafx.stage.Window::showingProperty).orElse(true))
            .orElse(false);
    private Runnable unsubscribe;

    public LogView() {
        this(text -> {
            var content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
        });
    }

    LogView(Consumer<String> clipboard) {
        this.clipboard = clipboard;
        list.setId("logList");
        list.getStylesheets().add(LogView.class.getResource("/styles/log.css").toExternalForm());
        category.setId("logCategory");
        level.setId("logLevel");
        search.setId("logSearch");
        search.setPromptText("Search logs");
        search.setMinWidth(65);
        HBox.setHgrow(search, Priority.ALWAYS);
        search.textProperty().addListener(obs -> filterRows());
        category.valueProperty().addListener(obs -> filterRows());
        level.valueProperty().addListener(obs -> filterRows());
        var reset = button("fas-undo", "Reset search and filters", () -> {
            search.clear();
            category.setValue(null);
            level.setValue(null);
        });
        var clear = button("fas-trash", "Clear all session entries", () -> {
            var dialog = new Alert(Alert.AlertType.CONFIRMATION, "Clear all session entries, including filtered entries?", ButtonType.CANCEL, ButtonType.OK);
            dialog.initOwner(getScene().getWindow());
            dialog.showAndWait().filter(ButtonType.OK::equals).ifPresent(choice -> store.clear());
        });
        clear.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(entries));
        var bar = new HBox(5, category, level, search, count, reset, clear);
        setMinWidth(0);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(5));
        setTop(bar);
        list.setItems(filtered);
        list.setCellFactory(view -> new EntryCell());
        list.setOnKeyPressed(e -> {
            if (e.isShortcutDown() && e.getCode() == KeyCode.C) {
                copy(list.getSelectionModel().getSelectedItem());
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                details(list.getSelectionModel().getSelectedItem());
                e.consume();
            }
        });
        setCenter(list);
        active.subscribe(showing -> {
            if (unsubscribe != null) {
                unsubscribe.run();
                unsubscribe = null;
            }
            if (showing) {
                unsubscribe = store.subscribe(this::scheduleRefresh);
                refresh();
            }
        });
        refresh();
    }

    private void scheduleRefresh() {
        if (scheduled.compareAndSet(false, true)) {
            Platform.runLater(() -> {
                scheduled.set(false);
                if (unsubscribe != null) {
                    refresh();
                }
            });
        }
    }

    private void refresh() {
        var selected = list.getSelectionModel().getSelectedItem();
        entries.setAll(store.snapshot());
        list.getSelectionModel().clearSelection();
        if (selected != null && filtered.contains(selected)) {
            list.getSelectionModel().select(selected);
        }
        updateCount();
    }

    private void filterRows() {
        filtered.setPredicate(row -> row.matches(category.getValue(), level.getValue(), search.getText()));
        updateCount();
    }

    private void updateCount() {
        count.setText(filtered.size() + " / " + entries.size());
        list.setPlaceholder(new Label(entries.isEmpty() ? "No activity this session" : "No matching entries"));
    }

    private static <T> ComboBox<T> filter(String label, T[] options) {
        var combo = new ComboBox<T>();
        combo.setPromptText(label);
        combo.setMinWidth(70);
        combo.setAccessibleText(label);
        combo.getItems().add(null);
        combo.getItems().addAll(java.util.Arrays.asList(options));
        combo.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item == null ? label : item.toString());
            }
        });
        return combo;
    }

    private final class EntryCell extends ListCell<LogEntry> {
        private final Label time = new Label();
        private final Label severity = new Label();
        private final Label source = new Label();
        private final Label message = new Label();
        private final Button copyButton = button("fas-copy", "Copy log entry", () -> copy(getItem()));
        private final HBox row;

        EntryCell() {
            time.getStyleClass().add("log-time");
            source.getStyleClass().addAll("log-chip", "log-source");
            copyButton.getStyleClass().add("log-copy");
            copyButton.setMinWidth(USE_PREF_SIZE);
            time.setMinWidth(USE_PREF_SIZE);
            severity.setMinWidth(USE_PREF_SIZE);
            source.setMinWidth(USE_PREF_SIZE);
            message.getStyleClass().add("log-message");
            message.setMinWidth(0);
            message.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(message, Priority.ALWAYS);
            var body = new HBox(6, time, severity, source, message);
            body.setAlignment(Pos.CENTER_LEFT);
            body.setMinWidth(0);
            HBox.setHgrow(body, Priority.ALWAYS);
            row = new HBox(6, body, copyButton);
            row.setAlignment(Pos.CENTER_LEFT);
            row.prefWidthProperty().bind(widthProperty().subtract(20));
            var compact = list.widthProperty().lessThan(570);
            time.textProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
                var entry = getItem();
                if (entry == null) {
                    return "";
                }
                String stamp = entry.dateTime();
                return compact.get() ? stamp.substring(11, 19) : stamp;
            }, itemProperty(), compact));
            var tooltip = new Tooltip();
            tooltip.setWrapText(true);
            tooltip.setMaxWidth(500);
            tooltip.textProperty().bind(accessibleTextProperty());
            Tooltip.install(body, tooltip);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            body.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2) {
                    details(getItem());
                }
            });
        }

        @Override
        protected void updateItem(LogEntry entry, boolean empty) {
            super.updateItem(entry, empty);
            if (empty || entry == null) {
                setGraphic(null);
                setAccessibleText(null);
                return;
            }
            severity.setText(entry.level().name());
            severity.getStyleClass().setAll("label", "log-chip", "log-" + entry.level().name().toLowerCase(java.util.Locale.ROOT));
            source.setText(entry.category().toString());
            message.setText(entry.message() + (entry.details().isBlank() ? "" : " - " + entry.details()));
            setAccessibleText(entry.summary());
            setGraphic(row);
        }
    }

    private Button button(String icon, String label, Runnable action) {
        var button = new Button(null, new FontIcon(icon));
        button.setAccessibleText(label);
        button.setTooltip(new Tooltip(label));
        button.setOnAction(e -> action.run());
        return button;
    }

    private void copy(LogEntry entry) {
        if (entry != null) {
            clipboard.accept(entry.summary());
        }
    }

    private void details(LogEntry entry) {
        if (entry != null) {
            var dialog = new Dialog<Void>();
            dialog.initOwner(getScene().getWindow());
            dialog.setTitle("Log entry");
            dialog.setHeaderText(entry.dateTime() + "   " + entry.category() + "   " + entry.level());
            var body = new TextArea(entry.message() + "\n\n" + entry.details());
            body.setEditable(false);
            body.setWrapText(true);
            body.setPrefRowCount(6);
            dialog.getDialogPane().setContent(body);
            dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            dialog.showAndWait();
        }
    }
}
