package com.sqlai.harness.ui;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

class AgentFxmlLoadTest {

    @BeforeAll
    static void initJavaFX() {
        try {
            Platform.startup(() -> {
            });
        } catch (IllegalStateException ignored) {
        }
    }

    @Test
    void allAgentFxmlViewsLoadCleanly() throws Exception {
        String[] paths = {
                "/fxml/agent/agent-view.fxml",
                "/fxml/agent/agent-settings-dialog.fxml",
                "/fxml/agent/message-item.fxml",
                "/fxml/agent/approval-card.fxml",
                "/fxml/workspace-view.fxml"
        };

        for (String path : paths) {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<Throwable> error = new AtomicReference<>();
            AtomicReference<Parent> root = new AtomicReference<>();

            Platform.runLater(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource(path));
                    root.set(loader.load());
                } catch (Throwable t) {
                    error.set(t);
                } finally {
                    latch.countDown();
                }
            });

            assertTrue(latch.await(15, TimeUnit.SECONDS), "Timed out loading " + path);
            assertNull(error.get(), () -> "Failed loading " + path + ": " + error.get());
            assertNotNull(root.get(), "Root was null for " + path);
        }
    }
}
