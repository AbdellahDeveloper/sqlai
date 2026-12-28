package com.sqlai.core.ui.components;

import com.sqlai.core.logging.*;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LogViewTest {
    @Test
    @SuppressWarnings("unchecked")
    void filtersLiveEventsAndRestoresHistoryAfterReopening() throws Exception {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
        }
        var store = LogStore.session();
        store.clear();
        LogCategory.SQL.info("Query started", "Inventory");
        var copied = new java.util.concurrent.atomic.AtomicReference<String>();
        var setup = new FutureTask<LogView>(() -> {
            var view = new LogView(copied::set);
            new Scene(view, 440, 180);
            view.applyCss();
            view.layout();
            return view;
        });
        Platform.runLater(setup);
        var view = setup.get(20, TimeUnit.SECONDS);
        LogCategory.SQL.success("Query completed", "Inventory");
        LogCategory.FILE.info("Script opened", "Inventory");
        var check = new FutureTask<Void>(() -> {
            var list = (ListView<LogEntry>) view.lookup("#logList");
            var category = (ComboBox<LogCategory>) view.lookup("#logCategory");
            var level = (ComboBox<Logger.Level>) view.lookup("#logLevel");
            var search = (TextField) view.lookup("#logSearch");
            view.applyCss();
            view.layout();
            list.getSelectionModel().select(1);
            var first = list.lookupAll(".list-cell").stream()
                    .filter(node -> node instanceof javafx.scene.control.ListCell<?> cell && cell.getIndex() == 0)
                    .findFirst().orElseThrow();
            assertEquals(2, first.lookupAll(".log-chip").size());
            var copy = (javafx.scene.control.Button) first.lookup(".log-copy");
            var message = (javafx.scene.control.Label) first.lookup(".log-message");
            assertFalse(message.isWrapText());
            assertTrue(message.getWidth() > 60);
            assertTrue(first.getBoundsInLocal().getHeight() <= copy.getHeight() + 8);
            assertTrue(copy.localToScene(copy.getBoundsInLocal()).getMaxX() <= list.getWidth());
            assertNotNull(copy.getTooltip());
            copy.fire();
            assertEquals(list.getItems().getFirst().summary(), copied.get());
            search.setText("INVENTORY");
            assertEquals(3, list.getItems().size());
            category.setValue(LogCategory.SQL);
            assertEquals(2, list.getItems().size());
            level.setValue(Logger.Level.SUCCESS);
            assertEquals("Query completed", list.getItems().getFirst().message());
            search.setText("missing");
            assertTrue(list.getItems().isEmpty());
            search.clear();
            var scene = view.getScene();
            scene.setRoot(new StackPane());
            LogCategory.SQL.success("Another query");
            assertEquals(1, list.getItems().size());
            scene.setRoot(view);
            assertEquals(2, list.getItems().size());
            assertEquals("Another query", list.getItems().getFirst().message());
            scene.setRoot(new StackPane());
            store.clear();
            return null;
        });
        Platform.runLater(check);
        check.get(15, TimeUnit.SECONDS);
    }
}
