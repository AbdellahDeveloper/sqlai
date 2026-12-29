package com.sqlai.harness.ui;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.sqlai.harness.events.TimelineItem;
import com.sqlai.harness.events.HarnessEvent.ToolStatus;
import com.sqlai.harness.model.ConversationRecord;
import com.sqlai.harness.persistence.SqliteConversationRepository;
import java.util.List;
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
        Platform.setImplicitExit(false);
    }

    @Test
    @SuppressWarnings("unchecked")
    void builtInModelIsVisibleAndProtectedFromBulkRemoval() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-settings-dialog.fxml"));
            loader.load();
            AgentSettingsController controller = loader.getController();
            var demo = com.sqlai.harness.model.ModelConfig.builder().id("builtin-freepi").modelId("deepseek")
                    .name("FreePI").isDefault(true).apiKey("demo-test").build();
            var personal = demo.toBuilder().id("personal").isDefault(false).name("Personal").build();
            controller.setFacade(new com.sqlai.harness.agents.AgentHarnessFacade() {
                @Override
                public List<com.sqlai.harness.model.ModelConfig> availableModels() {
                    return List.of(demo, personal);
                }
            }, null);
            var fields = loader.getNamespace();
            var list = (javafx.scene.control.ListView<com.sqlai.harness.model.ModelConfig>) fields.get("modelsListView");
            assertTrue(list.getSelectionModel().getSelectedItem() == demo);
            assertTrue(((javafx.scene.control.PasswordField) fields.get("apiKeyField")).getText().isEmpty());
            assertTrue(!((Parent) fields.get("modelForm")).isVisible());
            var select = (javafx.scene.control.Button) fields.get("selectVisible");
            select.fire();
            assertTrue(((javafx.scene.control.Button) fields.get("removeChecked")).getText().equals("(1)"));
            ((javafx.scene.control.TextField) fields.get("modelSearch")).setText("FreePI");
            assertTrue(list.getItems().equals(List.of(demo)));
            assertTrue(select.isDisabled());
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    @Test
    void conversationPickerFiltersTitlesAndKeepsSelection() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var books = ConversationRecord.create("Book loans", "ACT", null, "agent");
            var sales = ConversationRecord.create("Monthly sales", "PLAN", null, "agent");
            var dialog = SearchPicker.create("Find conversation", "Search conversations by title",
                    List.of(books, sales), sales, ConversationRecord::matchesSearch);
            var pane = dialog.getDialogPane();
            var search = (javafx.scene.control.TextField) pane.getContent().lookup(".text-field");
            var list = (javafx.scene.control.ListView<?>) pane.getContent().lookup(".list-view");
            var ok = pane.lookupButton(javafx.scene.control.ButtonType.OK);
            assertTrue(list.getSelectionModel().getSelectedItem() == sales);
            search.setText("  LOAN ");
            assertTrue(list.getItems().equals(List.of(books)));
            assertTrue(dialog.getResultConverter().call(javafx.scene.control.ButtonType.OK) == books);
            search.setText("missing");
            assertTrue(ok.isDisabled());
            search.clear();
            assertTrue(list.getItems().size() == 2 && !ok.isDisabled());
            assertNull(dialog.getResultConverter().call(javafx.scene.control.ButtonType.CANCEL));
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    @Test
    void newPromptScrollsPastEarlierMessages() throws Exception {
        var done = new java.util.concurrent.CompletableFuture<Void>();
        Platform.runLater(() -> {
            try {
                var loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-view.fxml"));
                Parent root = loader.load();
                new javafx.scene.Scene(root, 480, 560);
                AgentViewController controller = loader.getController();
                var pane = (javafx.scene.control.ScrollPane) loader.getNamespace().get("messagesScrollPane");
                var rows = (javafx.scene.layout.VBox) pane.getContent();
                rows.getChildren().add(new javafx.scene.control.Label("Earlier message\n".repeat(80)));
                root.applyCss();
                root.layout();
                assertTrue(rows.getHeight() > pane.getViewportBounds().getHeight());
                pane.setVvalue(pane.getVmin());
                controller.render(new TimelineItem.User("Latest prompt", "Act"));
                Platform.runLater(() -> {
                    try {
                        root.layout();
                        assertTrue(pane.getVvalue() == pane.getVmax());
                        var last = rows.getChildren().getLast();
                        assertTrue(last.localToScene(last.getBoundsInLocal()).getMaxY()
                                <= pane.localToScene(pane.getBoundsInLocal()).getMaxY() + 1);
                        done.complete(null);
                    } catch (Throwable error) {
                        done.completeExceptionally(error);
                    }
                });
            } catch (Throwable error) {
                done.completeExceptionally(error);
            }
        });
        done.get(15, TimeUnit.SECONDS);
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

    @Test
    void sqlBlocksAndCommitActionsUseNativeControls() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var message = new FXMLLoader(getClass().getResource("/fxml/agent/message-item.fxml"));
            Parent view = message.load();
            MessageItemController controller = message.getController();
            controller.setContent("Assistant", "", "Query\n```sql\nSELECT 1\n```", "msg-card-assistant");
            var sql = (javafx.scene.control.TextArea) view.lookup(".text-area");
            assertNotNull(sql);
            assertTrue(!sql.isEditable() && sql.getText().equals("SELECT 1"));
            var approval = new FXMLLoader(getClass().getResource("/fxml/agent/approval-card.fxml"));
            Parent card = approval.load();
            ApprovalCardController review = approval.getController();
            var decision = new java.util.concurrent.CompletableFuture<com.sqlai.harness.policy.ApprovalResponse>();
            review.configure("commit_transaction", "DELETE FROM demo", null, decision);
            assertNull(card.lookup("#approveSessionButton"));
            ((javafx.scene.control.Button) card.lookup("#rejectButton")).fire();
            assertTrue(decision.join().decision() == com.sqlai.harness.policy.ApprovalDecision.REJECT);
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void workspaceDraftPreservesUnsentText() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-view.fxml"));
            loader.load();
            AgentViewController controller = loader.getController();
            var input = (javafx.scene.control.TextArea) loader.getNamespace().get("promptInput");
            input.setText("Check the index");
            controller.draft("Explain this query\n\nSELECT 1");
            assertTrue(input.getText().equals("Check the index\n\nExplain this query\n\nSELECT 1"));
            assertTrue(!controller.isBusy());
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void referencesPreserveDraftAtCaret() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-view.fxml"));
            loader.load();
            AgentViewController controller = loader.getController();
            var input = (javafx.scene.control.TextArea) loader.getNamespace().get("promptInput");
            input.setText("Explain please");
            input.positionCaret(7);
            controller.insertReferences("@\"sales report.sql\"");
            assertTrue(input.getText().equals("Explain @\"sales report.sql\" please"));
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void composerKeepsSendOnRightWithOrWithoutUsage() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            Parent root = FXMLLoader.load(getClass().getResource("/fxml/agent/agent-view.fxml"));
            new javafx.scene.Scene(root, 420, 550);
            root.resize(420, 550);
            root.applyCss();
            assertTrue(root.lookup("#modelSelector") instanceof javafx.scene.control.Button);
            assertNull(root.lookup("#searchToggle"));
            assertNull(root.lookup("#findModelButton"));
            root.layout();
            var selector = root.lookup("#conversationSelector");
            assertTrue(selector instanceof AgentButton picker && picker.getText().equals("New Conversation"));
            var rename = root.lookup("#renameButton");
            assertTrue(selector.getParent() == rename.getParent());
            assertTrue(selector.getBoundsInParent().getMaxX() < rename.getBoundsInParent().getMinX());
            var send = root.lookup("#sendButton");
            var usage = (javafx.scene.control.Label) root.lookup("#usageLabel");
            for (String value : java.util.List.of("", "3%")) {
                usage.setText(value);
                root.layout();
                assertTrue(Math.abs(send.getBoundsInParent().getMaxX() - send.getParent().getLayoutBounds().getWidth()) < 2);
            }
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    @Test
    void decisionsRemoveThePromptAndRejectionKeepsOnlyTheToolCall() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var messages = new javafx.scene.layout.VBox();
            var details = new javafx.scene.control.TextArea("query");
            var tool = new javafx.scene.control.TitledPane("web_search - Running", details);
            messages.getChildren().add(tool);
            for (String button : java.util.List.of("#approveOnceButton", "#rejectButton")) {
                var loader = new FXMLLoader(getClass().getResource("/fxml/agent/approval-card.fxml"));
                Parent card = loader.load();
                messages.getChildren().add(card);
                ApprovalCardController review = loader.getController();
                var future = new java.util.concurrent.CompletableFuture<com.sqlai.harness.policy.ApprovalResponse>();
                review.configure("web_search", "query", null, future);
                assertNull(card.lookup("#rejectReasonField"));
                assertTrue(card.lookup("#queryLabel").isVisible());
                ((javafx.scene.control.Button) card.lookup(button)).fire();
                assertTrue(future.isDone());
                assertTrue(messages.getChildren().equals(java.util.List.of(tool)));
            }
            AgentViewController.renderToolResult(tool, new com.sqlai.harness.events.TimelineItem.Result(
                    "call", "web_search", "internal rejection", com.sqlai.harness.events.HarnessEvent.ToolStatus.REJECTED, 10));
            assertTrue(tool.getText().equals("web_search - Rejected"));
            assertTrue(!tool.isExpanded() && details.getText().equals("query"));
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void reopensInExecutionOrder(@org.junit.jupiter.api.io.TempDir java.nio.file.Path directory) throws Exception {
        var database = directory.resolve("project.db");
        var repository = new SqliteConversationRepository();
        var conversation = ConversationRecord.create("Test", "PLAN", "model", "agent");
        repository.saveConversation(database, conversation);
        var chat = conversation.conversationId();
        List<TimelineItem> items = List.of(
                new TimelineItem.User("Find docs", "Plan"),
                new TimelineItem.Assistant("First search", List.of(), true),
                new TimelineItem.Call("1", "web_search", "first"),
                new TimelineItem.Result("1", "web_search", "", ToolStatus.REJECTED, 10),
                new TimelineItem.Assistant("Second search", List.of(), true),
                new TimelineItem.Call("2", "web_search", "second"),
                new TimelineItem.Result("2", "web_search", "docs", ToolStatus.DONE, 20),
                new TimelineItem.Assistant("Found", List.of("https://example.org"), false),
                new TimelineItem.Finished(false, 3));
        items.forEach(item -> repository.appendMessage(database, item.save(chat)));
        var loaded = repository.listMessages(database, chat).stream().map(TimelineItem::from).toList();
        org.junit.jupiter.api.Assertions.assertEquals(items, loaded);
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-view.fxml"));
            loader.load();
            AgentViewController controller = loader.getController();
            loaded.forEach(controller::render);
            var rows = ((javafx.scene.layout.VBox) loader.getNamespace().get("messagesContainer")).getChildren();
            assertTrue(rows.size() == 7);
            assertTrue(rows.get(1).lookup("#roleLabel").isVisible());
            assertTrue(!rows.get(3).lookup("#roleLabel").isManaged());
            assertTrue(!rows.get(5).lookup("#roleLabel").isVisible());
            var rejected = (javafx.scene.control.TitledPane) rows.get(2);
            assertTrue(rejected.getText().equals("web_search - Rejected") && !rejected.isExpanded());
            var completed = (javafx.scene.control.TitledPane) rows.get(4);
            assertTrue(completed.getText().equals("web_search - Done - 20 ms"));
            assertTrue(((javafx.scene.control.TextArea) completed.getContent()).getText().equals("Arguments\nsecond\n\nResult\ndocs"));
            assertTrue(((javafx.scene.control.Label) rows.getLast()).getText().equals("Done - 3 steps"));
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void toolFirstRepliesKeepEachPromptSeparate() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-view.fxml"));
            loader.load();
            AgentViewController controller = loader.getController();
            var rows = ((javafx.scene.layout.VBox) loader.getNamespace().get("messagesContainer")).getChildren();
            var approvals = (javafx.scene.control.ComboBox<?>) loader.getNamespace().get("approvalSelector");
            assertTrue(approvals.getItems().size() == 3);
            assertTrue(approvals.getValue() == com.sqlai.harness.policy.ApprovalMode.ALWAYS);
            assertNotNull(approvals.getTooltip());
            for (String prompt : List.of("List tables", "Show books")) {
                int start = rows.size();
                controller.render(new TimelineItem.User(prompt, "Act"));
                var user = rows.get(start);
                var body = (javafx.scene.control.Label) user.lookup("#bodyLabel");
                assertTrue(((javafx.scene.control.Label) user.lookup("#roleLabel")).getText().equals("You"));
                for (String name : List.of("list_tables", "run_select")) {
                    controller.render(new TimelineItem.Call(name, name, "{}"));
                    controller.render(new TimelineItem.Result(name, name, "books", ToolStatus.DONE, 5));
                }
                controller.render(new TimelineItem.Assistant("Found books", List.of(), false));
                controller.render(new TimelineItem.Finished(false, 3));
                assertTrue(body.isVisible() && body.isManaged() && body.getText().equals(prompt));
                var badge = (javafx.scene.control.Label) rows.get(start + 1).lookup(".msg-role-label");
                assertTrue(badge.isVisible() && badge.getText().equals("Assistant"));
                assertTrue(rows.get(start + 2) instanceof javafx.scene.control.TitledPane);
                assertTrue(rows.get(start + 3) instanceof javafx.scene.control.TitledPane);
                assertTrue(!rows.get(start + 4).lookup("#roleLabel").isManaged());
            }
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void historyLoadsRecentTurnsAndPrependsEarlierMessages() throws Exception {
        var done = new java.util.concurrent.CompletableFuture<Void>();
        Platform.runLater(() -> {
            try {
                var loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-view.fxml"));
                loader.load();
                AgentViewController controller = loader.getController();
                var rows = ((javafx.scene.layout.VBox) loader.getNamespace().get("messagesContainer")).getChildren();
                var send = (javafx.scene.control.Button) loader.getNamespace().get("sendButton");
                var items = new java.util.ArrayList<TimelineItem>();
                for (int i = 0; i < 8; i++) {
                    items.add(new TimelineItem.User("Prompt " + i, "Plan"));
                    items.add(new TimelineItem.Assistant("**Reply** " + i, List.of(), false));
                    items.add(new TimelineItem.Finished(false, 1));
                }
                send.disableProperty().addListener((obs, oldValue, disabled) -> {
                    if (!disabled) {
                        Platform.runLater(() -> {
                            try {
                                if (rows.getFirst() instanceof javafx.scene.control.Button earlier) {
                                    assertTrue(rows.size() == 19);
                                    earlier.fire();
                                } else {
                                    assertTrue(rows.size() == 24);
                                    for (int i = 0; i < 8; i++) {
                                        var body = (javafx.scene.control.Label) rows.get(3 * i).lookup("#bodyLabel");
                                        assertTrue(body.getText().equals("Prompt " + i));
                                    }
                                    done.complete(null);
                                }
                            } catch (Throwable error) {
                                done.completeExceptionally(error);
                            }
                        });
                    }
                });
                controller.renderPage(items, items.size(), true);
            } catch (Throwable error) {
                done.completeExceptionally(error);
            }
        });
        done.get(20, TimeUnit.SECONDS);
    }

    @Test
    @SuppressWarnings("unchecked")
    void modelListsWrapAtWorkspaceZoom() throws Exception {
        var task = new java.util.concurrent.FutureTask<Void>(() -> {
            var size = new AgentWindowSize(20, new javafx.geometry.Rectangle2D(0, 0, 1100, 760));
            var loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-settings-dialog.fxml"));
            javafx.scene.layout.BorderPane root = loader.load();
            var models = (javafx.scene.control.ListView<com.sqlai.harness.model.ModelConfig>) loader.getNamespace().get("modelsListView");
            var model = com.sqlai.harness.model.ModelConfig.builder().name("antigravity/gemini-4-hydrogen-medium")
                    .modelId("gemini-4-hydrogen-medium").provider(com.sqlai.harness.model.ModelProviderType.ANTIGRAVITY).build();
            models.setItems(javafx.collections.FXCollections.observableArrayList(model));
            size.apply(root, 78, 46);
            new javafx.scene.Scene(root);
            root.applyCss();
            root.layout();
            assertTrue(root.getWidth() <= size.bounds().getWidth());
            assertTrue(root.getHeight() <= size.bounds().getHeight());
            var picker = SearchPicker.create("Find model", "Search", java.util.Collections.nCopies(20, model), model, (m, q) -> true);
            var pane = picker.getDialogPane();
            size.apply(pane, 42, 19);
            pane.resize(pane.getPrefWidth(), pane.getPrefHeight());
            pane.applyCss();
            pane.layout();
            assertTrue(picker.isResizable());
            for (var list : List.of(models, (javafx.scene.control.ListView<?>) pane.lookup(".list-view"))) {
                var cell = list.lookupAll(".list-cell").stream().map(javafx.scene.control.ListCell.class::cast)
                        .filter(c -> !c.isEmpty()).findFirst().orElseThrow();
                assertTrue(cell.isWrapText());
                assertTrue(list.lookupAll(".scroll-bar").stream()
                        .filter(javafx.scene.control.ScrollBar.class::isInstance)
                        .map(javafx.scene.control.ScrollBar.class::cast)
                        .noneMatch(bar -> bar.getOrientation() == javafx.geometry.Orientation.HORIZONTAL && bar.isVisible()));
                assertTrue(cell.getWidth() <= list.getWidth());
                assertTrue(cell.getFont().getSize() >= 19);
            }
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }
}
