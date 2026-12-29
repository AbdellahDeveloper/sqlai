package com.sqlai.core.ui.controllers;

import com.sqlai.harness.tools.ScriptReview.Change;
import eu.mihosoft.monacofx.MonacoFX;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScriptDiffTest {
    @org.junit.jupiter.api.BeforeAll
    static void start() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
        }
    }

    @Test
    void monacoComputesInlineDiff() throws Exception {
        var result = new CompletableFuture<Boolean>();
        Platform.runLater(() -> {
            var diff = new ScriptDiff(new Change(Path.of("demo.sql"), "demo.sql", "SELECT 1;", "SELECT 'a';\nSELECT 2;"));
            new javafx.scene.Scene(diff, 800, 500);
            diff.applyCss();
            diff.layout();
            var engine = ((MonacoFX) diff.getChildren().getFirst()).getWebEngine();
            var poll = new Timeline();
            poll.setCycleCount(100);
            poll.getKeyFrames().add(new KeyFrame(Duration.millis(200), e -> {
                if (Boolean.TRUE.equals(engine.executeScript("typeof review !== 'undefined' && !!review.getLineChanges() && review.getLineChanges().length > 0"))) {
                    poll.stop();
                    diff.setFontSize(19);
                    result.complete(Boolean.TRUE.equals(engine.executeScript(
                            "review.getModifiedEditor().getOption(monaco.editor.EditorOption.fontSize) === 19")));
                }
            }));
            poll.setOnFinished(e -> result.complete(false));
            poll.play();
        });
        assertTrue(result.get(30, TimeUnit.SECONDS));
    }

    @Test
    void reviewButtonsPreviewAndResolveProposals(@org.junit.jupiter.api.io.TempDir Path root) throws Exception {
        var result = new java.util.concurrent.FutureTask<Void>(() -> {
            var review = new com.sqlai.harness.tools.ScriptReview(root, () -> {});
            var opened = new java.util.ArrayList<Path>();
            var bridge = new WorkspaceEditorBridge(new javafx.scene.control.TabPane(), r -> {}, dir -> {},
                    review, opened::add, path -> false);
            var loader = new javafx.fxml.FXMLLoader(getClass().getResource("/fxml/agent/agent-view.fxml"));
            loader.load();
            com.sqlai.harness.ui.AgentViewController controller = loader.getController();
            controller.setProjectContext(null, null, bridge);
            var rows = (javafx.scene.layout.VBox) loader.getNamespace().get("reviewRows");
            var panel = (javafx.scene.control.ScrollPane) loader.getNamespace().get("reviewScroll");
            for (String action : java.util.List.of("Reject All", "Accept All")) {
                for (String name : java.util.List.of("a.sql", "b.sql", "c.sql")) {
                    review.stage(name, "SELECT 1", true);
                }
                controller.refreshProposals();
                assertTrue(panel.isVisible());
                assertEquals(7, rows.getChildren().size());
                for (int i = 1; i < rows.getChildren().size(); i += 2) {
                    assertInstanceOf(javafx.scene.control.Separator.class, rows.getChildren().get(i));
                }
                ((javafx.scene.control.Hyperlink)rows.lookup(".hyperlink")).fire();
                assertEquals(root.resolve("scripts/a.sql"), opened.getLast());
                var first = (javafx.scene.layout.HBox) rows.getChildren().getFirst();
                ((javafx.scene.control.Button) first.getChildren().get(1)).fire();
                assertEquals(2, review.changes().size());
                var summary = (javafx.scene.layout.HBox) rows.getChildren().getLast();
                summary.getChildren().stream().filter(node -> node instanceof javafx.scene.control.Button button
                        && button.getText().equals(action)).map(javafx.scene.control.Button.class::cast).findFirst().orElseThrow().fire();
                assertFalse(panel.isVisible());
                assertTrue(review.changes().isEmpty());
                assertEquals(action.startsWith("Accept"), java.nio.file.Files.exists(root.resolve("scripts/b.sql")));
            }
            return null;
        });
        Platform.runLater(result);
        result.get(20, TimeUnit.SECONDS);
    }
}
