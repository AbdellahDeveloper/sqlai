package com.sqlai.harness.ui;

import static com.sqlai.core.logging.LogCategory.FILE;
import static com.sqlai.core.logging.LogCategory.AGENT;
import static com.sqlai.core.logging.LogCategory.CONNECTION;
import static com.sqlai.core.logging.LogCategory.SCHEMA;

import com.sqlai.harness.policy.ApprovalMode;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;


import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.resolver.DefaultProjectPathResolver;
import com.sqlai.harness.agents.AgentHarnessFacade;
import com.sqlai.harness.events.HarnessEvent;
import com.sqlai.harness.model.ConversationRecord;
import com.sqlai.harness.events.TimelineItem;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.policy.AgentMode;
import com.sqlai.harness.policy.ApprovalResponse;
import com.sqlai.harness.risk.RiskAssessment;
import com.sqlai.harness.tools.EditorBridge;
import com.sqlai.harness.tools.ScriptReview.Change;
import com.sqlai.harness.tools.SqlScripts;
import com.sqlai.harness.tools.ToolExecutionContext;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import com.sqlai.harness.llm.FreePiModel;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TitledPane;
import java.util.Map;
import java.util.HashMap;

public class AgentViewController {

    @FXML
    private Button conversationSelector;
    private List<ConversationRecord> conversations = List.of();

    @FXML
    private ScrollPane messagesScrollPane;

    @FXML
    private VBox messagesContainer;

    @FXML
    private TextArea promptInput;

    @FXML
    private ComboBox<AgentMode> modeSelector;
    @FXML private ComboBox<String> databaseSelector;
    @FXML private ScrollPane reviewScroll;
    @FXML private VBox reviewRows;
    @FXML
    private ComboBox<ApprovalMode> approvalSelector;

    @FXML
    private Button modelSelector;
    @FXML private Button newChatButton;
    @FXML private Button deleteButton;
    @FXML private Button renameButton;
    @FXML private Button settingsButton;
    @FXML private Label usageLabel;
    private final com.sqlai.harness.web.SearchSettings web = new com.sqlai.harness.web.SearchSettings();
    private boolean running;
    private final Map<String, TitledPane> toolCards = new HashMap<>();

    @FXML
    private Button sendButton;

    @FXML
    private Button cancelButton;

    private final AgentHarnessFacade facade = new AgentHarnessFacade();
    private final DefaultProjectPathResolver pathResolver = new DefaultProjectPathResolver();

    private Project project;
    private ConnectionConfig connectionConfig;
    private EditorBridge editorBridge;
    private Path projectDbPath;
    private Path projectRoot;
    private ConversationRecord currentConversation;
    private MessageItemController streamingAssistantController;
    private boolean scrollScheduled;
    private boolean sentMessagePendingLayout;
    private int historyVersion;
    private boolean restoring;
    private Button earlier;
    private boolean assistantShown;
    private boolean failed;
    private final Label progress = new Label();
    private List<ModelConfig> cachedModels = List.of();
    private ModelConfig selectedModel;

    @FXML
    private void initialize() {
        approvalSelector.getItems().setAll(ApprovalMode.values());
        approvalSelector.valueProperty().addListener((obs, old, mode) -> {
            facade.clearSessionApprovals();
            approvalSelector.setTooltip(new javafx.scene.control.Tooltip(mode.description()));
        });
        approvalSelector.setValue(ApprovalMode.ALWAYS);
        modeSelector.setItems(FXCollections.observableArrayList(AgentMode.PLAN, AgentMode.ACT));
        modeSelector.getSelectionModel().select(AgentMode.PLAN);

        modeSelector.valueProperty().addListener((obs, old, mode) -> facade.clearSessionApprovals());

        promptInput.setTooltip(new javafx.scene.control.Tooltip("Drop .sql files or folders from SQL Scripts to reference them"));
        promptInput.addEventFilter(DragEvent.DRAG_OVER, event -> {
            if (event.getDragboard().hasFiles()) {
                event.acceptTransferModes(TransferMode.COPY, TransferMode.LINK);
                event.consume();
            }
        });
        promptInput.addEventFilter(DragEvent.DRAG_DROPPED, event -> {
            if (!event.getDragboard().hasFiles()) {
                return;
            }
            event.consume();
            try {
                insertReferences(SqlScripts.references(projectRoot, event.getDragboard().getFiles()));
                event.setDropCompleted(true);
            } catch (IllegalStateException | IllegalArgumentException | SecurityException ex) {
                FILE.warning("Script reference rejected", "Choose SQL files or folders inside SQL Scripts");
                event.setDropCompleted(false);
                Platform.runLater(() -> new Alert(Alert.AlertType.WARNING,
                        "Drop only .sql files or folders inside this project's SQL Scripts folder.").show());
            }
        });
        promptInput.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER && !event.isShiftDown()) {
                event.consume();
                handleSend();
            }
        });

        subscribeToEvents();
        refreshSelectors();
        startNewConversationObject();
    }

    void insertReferences(String references) {
        int caret = promptInput.getCaretPosition();
        String text = promptInput.getText();
        String prefix = caret > 0 && !Character.isWhitespace(text.charAt(caret - 1)) ? " " : "";
        String suffix = caret == text.length() || !Character.isWhitespace(text.charAt(caret)) ? " " : "";
        promptInput.requestFocus();
        promptInput.insertText(caret, prefix + references + suffix);
    }

    public void draft(String prompt) {
        String existing = promptInput.getText();
        promptInput.appendText((existing.isBlank() ? "" : "\n\n") + prompt);
        promptInput.requestFocus();
        promptInput.positionCaret(promptInput.getLength());
    }

    public boolean isBusy() {
        return running || restoring;
    }

    public void selectDatabase(String database) {
        databaseSelector.setValue(database);
        databaseSelector.getEditor().setText(database);
    }

    public void shutdown() {
        historyVersion++;
        facade.cancelCurrentRun();
    }

    public void setProjectContext(Project project, ConnectionConfig connectionConfig, EditorBridge editorBridge) {
        facade.cancelCurrentRun();
        startNewConversationObject();
        projectDbPath = null;
        projectRoot = null;
        conversations = List.of();
        this.project = project;
        this.connectionConfig = connectionConfig;
        this.editorBridge = editorBridge;
        refreshProposals();
        databaseSelector.setPromptText("Database");
        databaseSelector.getItems().clear();
        databaseSelector.setValue(null);
        databaseSelector.getEditor().clear();
        if (project != null) {
            this.projectDbPath = pathResolver.resolveDatabasePath(project.getName());
            this.projectRoot = project.getDirectoryPath();
            discoverDatabases(project, connectionConfig);
            refreshConversations();
        }
    }

    public void refreshProposals() {
        var changes = editorBridge == null ? List.<Change>of() : editorBridge.review().changes();
        reviewRows.getChildren().clear();
        reviewScroll.setManaged(!changes.isEmpty());
        reviewScroll.setVisible(!changes.isEmpty());
        if (changes.isEmpty()) {
            return;
        }
        for (var change : changes) {
            var link = new javafx.scene.control.Hyperlink(change.path().getFileName().toString());
            link.setTooltip(new javafx.scene.control.Tooltip("Compare " + change.name()));
            link.setOnAction(e -> editorBridge.preview(change));
            var title = new HBox(4, link, new Label(change.created() ? "New" : "Modified"));
            title.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            link.setMinWidth(0);
            reviewRow(title, List.of(change), "");
        }
        reviewRow(new Label(changes.size() + (changes.size() == 1 ? " file" : " files")), changes, " All");
    }

    private void reviewRow(javafx.scene.layout.Region title, List<Change> changes, String suffix) {
        title.setMinWidth(0);
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, javafx.scene.layout.Priority.ALWAYS);
        var row = new HBox(5, title);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        for (boolean accept : new boolean[]{false, true}) {
            var button = new Button((accept ? "Accept" : "Reject") + suffix);
            button.setMinWidth(Button.USE_PREF_SIZE);
            button.setTooltip(new javafx.scene.control.Tooltip(button.getText() + " proposed changes"));
            button.setOnAction(e -> {
                var errors = new java.util.ArrayList<String>();
                for (var change : changes) {
                    try {
                        editorBridge.resolve(change, accept);
                    } catch (IOException | RuntimeException ex) {
                        FILE.error("Could not resolve " + change.name(), ex);
                        errors.add(change.name() + " — " + ex.getMessage());
                    }
                }
                refreshProposals();
                if (!errors.isEmpty()) {
                    new Alert(Alert.AlertType.ERROR, String.join("\n", errors)).show();
                }
            });
            row.getChildren().add(button);
        }
        if (!reviewRows.getChildren().isEmpty()) {
            reviewRows.getChildren().add(new javafx.scene.control.Separator());
        }
        reviewRows.getChildren().add(row);
    }

    private void discoverDatabases(Project owner, ConnectionConfig config) {
        String configured = owner.getDatabaseName();
        if (configured == null || configured.isBlank()) {
            configured = config.getDatabase();
        }
        if (configured != null && !configured.isBlank()) {
            databaseSelector.setValue(configured);
            databaseSelector.getEditor().setText(configured);
        }
        var context = new ToolExecutionContext(owner.getDbType(), config, projectRoot, null, 200, 30);
        Thread.startVirtualThread(() -> {
            try (var connection = context.openDatabaseConnection()) {
                String catalog = connection.getCatalog();
                var repo = context.getDatabaseProvider().createMetadataRepository(connection);
                List<String> choices;
                try {
                    choices = repo.listDatabases(false);
                } catch (java.sql.SQLException denied) {
                    SCHEMA.error("Could not list databases", denied);
                    choices = List.of();
                }
                var available = choices;
                String fallback = catalog != null && !catalog.isBlank() ? catalog
                        : choices.size() == 1 ? choices.getFirst() : null;
                Platform.runLater(() -> {
                    if (connectionConfig != config) {
                        return;
                    }
                    String typed = databaseSelector.getEditor().getText();
                    databaseSelector.getItems().setAll(available);
                    String selected = typed.isBlank() ? fallback : typed;
                    databaseSelector.setValue(selected);
                    databaseSelector.getEditor().setText(selected == null ? "" : selected);
                });
            } catch (java.sql.SQLException e) {
                CONNECTION.error("Could not discover the default database", e);
                Platform.runLater(() -> {
                    if (connectionConfig == config) {
                        databaseSelector.setPromptText("Enter database name");
                    }
                });
            }
        });
    }

    public void refreshSelectors() {
        String previous = selectedModel == null || FreePiModel.shared(selectedModel) ? null : selectedModel.getId();
        cachedModels = facade.availableModels();
        selectModel(previous);
    }

    private void selectModel(String id) {
        var defaultModel = cachedModels.stream().filter(ModelConfig::isDefault).findFirst()
                .orElse(cachedModels.isEmpty() ? null : cachedModels.getFirst());
        selectedModel = cachedModels.stream().filter(m -> m.getId().equals(id)).findFirst().orElse(defaultModel);
        boolean shared = FreePiModel.shared(selectedModel);
        modelSelector.setText(selectedModel == null ? "Select model" :
                shared ? selectedModel.getName() : selectedModel.toString());
        modelSelector.getTooltip().setText(shared
                ? "Shared testing model. FreePI receives your prompts and tool results. Avoid sensitive data."
                : "Search and select a model");
    }

    @FXML
    private void findModel() {
        if (cachedModels.isEmpty()) {
            handleOpenSettings();
            return;
        }
        SearchPicker.show(modelSelector, "Find model", "Search models and providers", cachedModels, selectedModel, ModelConfig::matchesSearch)
                .ifPresent(model -> selectModel(model.getId()));
    }

    @FXML
    private void handleRename() {
        if (running || savedConversation() == null) {
            return;
        }
        var dialog = new TextInputDialog(currentConversation.title());
        dialog.initOwner(sendButton.getScene().getWindow());
        dialog.setTitle("Rename conversation");
        dialog.setHeaderText("Conversation title");
        dialog.showAndWait().map(String::trim).filter(title -> !title.isBlank()).ifPresent(title -> {
            currentConversation = updatedConversation(title);
            facade.saveConversation(projectDbPath, currentConversation);
            refreshConversations();
        });
    }

    @FXML
    private void handleDelete() {
        if (running || savedConversation() == null) {
            return;
        }
        var dialog = new Alert(Alert.AlertType.CONFIRMATION, "Delete this conversation and its messages?",
                ButtonType.CANCEL, ButtonType.OK);
        dialog.initOwner(sendButton.getScene().getWindow());
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            facade.deleteConversation(projectDbPath, currentConversation.conversationId());
            AGENT.info("Conversation deleted");
            handleNewChat();
            refreshConversations();
        }
    }

    private ConversationRecord updatedConversation(String title) {
        return new ConversationRecord(currentConversation.conversationId(), title, modeSelector.getValue().name(),
                selectedModel == null ? null : selectedModel.getId(), AgentHarnessFacade.builtInHarness().getId(),
                currentConversation.createdAt());
    }

    private ConversationRecord savedConversation() {
        return conversations.stream().filter(chat -> active(chat.conversationId())).findFirst().orElse(null);
    }

    @FXML
    private void findConversation() {
        SearchPicker.show(conversationSelector, "Find conversation", "Search conversations by title",
                        conversations, savedConversation(), ConversationRecord::matchesSearch)
                .filter(chat -> !active(chat.conversationId()))
                .ifPresent(this::loadConversation);
    }

    private void refreshConversations() {
        conversations = projectDbPath == null ? List.of() : facade.listConversations(projectDbPath);
        setRunningState(running);
    }

    private void loadConversation(ConversationRecord conversation) {
        facade.clearSessionApprovals();
        this.currentConversation = conversation;
        modeSelector.setValue(AgentMode.valueOf(conversation.mode()));
        selectModel(conversation.modelId());
        usageLabel.setText("");
        setRunningState(running);
        clearTimeline();
        if (projectDbPath == null) {
            return;
        }
        int version = historyVersion;
        var database = projectDbPath;
        restoring = true;
        sendButton.setDisable(true);
        messagesContainer.getChildren().add(new Label("Loading conversation…"));
        CompletableFuture.supplyAsync(() -> facade.listMessages(database, conversation.conversationId())
                .stream().map(TimelineItem::from).filter(java.util.Objects::nonNull).toList())
                .whenCompleteAsync((items, error) -> {
                    if (version != historyVersion) {
                        return;
                    }
                    messagesContainer.getChildren().clear();
                    if (error != null) {
                        AGENT.error("Could not load conversation", error);
                        messagesContainer.getChildren().add(new Label("Could not load conversation"));
                        restoring = false;
                        sendButton.setDisable(false);
                        return;
                    }
                    renderPage(items, items.size(), true);
                }, Platform::runLater);
    }

    void renderPage(List<TimelineItem> items, int end, boolean newest) {
        int version = historyVersion;
        restoring = true;
        sendButton.setDisable(true);
        int start = Math.max(0, end - 18);
        while (start > 0 && !(items.get(start) instanceof TimelineItem.User)) {
            start--;
        }
        var rows = messagesContainer.getChildren();
        var batch = new java.util.ArrayList<Node>();
        if (earlier != null) {
            rows.remove(earlier);
        }
        double height = messagesContainer.getHeight();
        double position = messagesScrollPane.getVvalue();
        int first = start;
        new javafx.animation.AnimationTimer() {
            int index = first;

            @Override
            public void handle(long now) {
                if (version != historyVersion) {
                    stop();
                    return;
                }
                long deadline = System.nanoTime() + 5_000_000;
                while (index < end && System.nanoTime() < deadline) {
                    int offset = rows.size();
                    render(items.get(index++));
                    if (!newest && rows.size() > offset) {
                        batch.addAll(rows.subList(offset, rows.size()));
                        rows.remove(offset, rows.size());
                    }
                }
                if (index < end) {
                    return;
                }
                stop();
                stopTools();
                if (!newest) {
                    rows.addAll(0, batch);
                }
                if (first > 0) {
                    earlier = new Button("Load earlier messages");
                    earlier.setTooltip(new javafx.scene.control.Tooltip("Show the previous part of this conversation"));
                    earlier.setOnAction(e -> renderPage(items, first, false));
                    rows.addFirst(earlier);
                } else {
                    earlier = null;
                }
                restoring = false;
                sendButton.setDisable(false);
                if (newest) {
                    scrollToBottom();
                } else {
                    Platform.runLater(() -> {
                        if (version != historyVersion) {
                            return;
                        }
                        messagesScrollPane.layout();
                        double view = messagesScrollPane.getViewportBounds().getHeight();
                        double range = messagesContainer.getHeight() - view;
                        if (range > 0) {
                            messagesScrollPane.setVvalue(1 - Math.max(0, height - view) * (1 - position) / range);
                        }
                    });
                }
            }
        }.start();
    }

    private void startNewConversationObject() {
        facade.clearSessionApprovals();
        usageLabel.setText("");
        AgentMode mode = modeSelector.getValue() != null ? modeSelector.getValue() : AgentMode.PLAN;
        String modelId = selectedModel != null ? selectedModel.getId() : null;
        currentConversation = ConversationRecord.create("New Chat", mode.name(), modelId, AgentHarnessFacade.builtInHarness().getId());
        setRunningState(running);
        clearTimeline();
    }

    private void clearTimeline() {
        sentMessagePendingLayout = false;
        historyVersion++;
        earlier = null;
        restoring = false;
        sendButton.setDisable(false);
        messagesContainer.getChildren().clear();
        toolCards.clear();
        resetTurn();
    }

    private void resetTurn() {
        assistantShown = false;
        failed = false;
        streamingAssistantController = null;
    }

    @FXML
    private void handleNewChat() {
        startNewConversationObject();
    }

    @FXML
    private void handleSend() {
        if (running || restoring) {
            return;
        }
        String prompt = promptInput.getText();
        if (prompt == null || prompt.isBlank()) {
            return;
        }

        if (selectedModel == null) {
            addMessageCard("System", "Configuration", "Please add and select a model in Settings first.", "msg-card-error");
            return;
        }

        if (currentConversation == null) {
            startNewConversationObject();
        }
        String title = savedConversation() == null
                ? prompt.strip().lines().findFirst().orElse("New chat") : currentConversation.title();
        if (savedConversation() == null && title.length() > 40) {
            title = title.substring(0, 40) + "...";
        }
        currentConversation = updatedConversation(title);
        usageLabel.setText("");
        promptInput.clear();
        render(new TimelineItem.User(prompt, modeSelector.getValue().getDisplayName()));
        updateProgress("Generating...");
        setRunningState(true);

        String dbType = project != null ? project.getDbType() : null;
        ToolExecutionContext context = new ToolExecutionContext(dbType, connectionConfig, projectRoot, editorBridge, 200, 30, approvalSelector.getValue());

        context.selectDatabase(databaseSelector.getEditor().getText());
        if (selectedModel.isSupportsTools()) {
            context.enableSearch(web.provider());
        }

        facade.sendMessage(
                projectDbPath,
                currentConversation,
                prompt,
                modeSelector.getValue(),
                selectedModel,
                context,
                this::requestApprovalInUi
        ).whenComplete((v, ex) -> Platform.runLater(() -> {
            setRunningState(false);
            if (ex != null) {
                AGENT.error("Could not save or run the message", ex);
                render(new TimelineItem.Error("Could not save or run this message"));
                stopTools();
            }
            refreshConversations();
        }));
    }

    @FXML
    private void handleCancel() {
        cancelButton.setDisable(true);
        updateProgress("Stopping...");
        facade.cancelCurrentRun();
    }

    @FXML
    public void handleOpenSettings() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-settings-dialog.fxml"));
            javafx.scene.layout.BorderPane root = loader.load();
            AgentWindowSize.from(sendButton).apply(root, 78, 46);
            AgentSettingsController controller = loader.getController();
            controller.setFacade(facade, this::refreshSelectors);

            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            if (sendButton.getScene() != null && sendButton.getScene().getWindow() != null) {
                stage.initOwner(sendButton.getScene().getWindow());
            }
            stage.setTitle("Agent settings");
            stage.setScene(new Scene(root));
            stage.showAndWait();
        } catch (IOException e) {
            AGENT.error("Could not open assistant settings", e);
            addMessageCard("System", "Error", "Failed to open settings: " + e.getMessage(), "msg-card-error");
        }
    }

    private void updateProgress(String status) {
        progress.setText(status);
        messagesContainer.getChildren().remove(progress);
        messagesContainer.getChildren().add(progress);
        scrollToBottom();
    }

    private MessageItemController assistantCard() {
        messagesContainer.getChildren().remove(progress);
        if (streamingAssistantController == null) {
            streamingAssistantController = addMessageCard(assistantShown ? "" : "Assistant", "", "", "msg-card-assistant");
            assistantShown = true;
        }
        return streamingAssistantController;
    }

    private void stopTools() {
        toolCards.values().forEach(pane -> pane.setText(pane.getText().replace(" - Running", " - Stopped")));
        toolCards.clear();
    }

    void render(TimelineItem item) {
        messagesContainer.getChildren().remove(progress);
        switch (item) {
            case null -> { }
            case TimelineItem.User user -> {
                stopTools();
                resetTurn();
                addMessageCard("You", user.mode(), user.text(), "msg-card-user");
                sentMessagePendingLayout = !restoring;
            }
            case TimelineItem.Assistant text -> {
                if (!text.text().isBlank() || !text.sources().isEmpty() || streamingAssistantController != null) {
                    var card = assistantCard();
                    card.finish(text.text());
                    card.showSources(text.sources());
                }
            }
            case TimelineItem.Call call -> {
                if (!assistantShown) {
                    var badge = new Label("Assistant");
                    badge.getStyleClass().add("msg-role-label");
                    var header = new HBox(badge);
                    header.getStyleClass().add("msg-card-assistant");
                    messagesContainer.getChildren().add(header);
                    assistantShown = true;
                }
                var details = new TextArea("Arguments\n" + call.arguments());
                details.setEditable(false);
                details.setWrapText(true);
                details.setPrefRowCount(6);
                var pane = new TitledPane(call.name() + " - Running", details);
                pane.setMinWidth(0);
                pane.setExpanded(false);
                toolCards.put(call.id(), pane);
                messagesContainer.getChildren().add(pane);
            }
            case TimelineItem.Result result -> {
                var pane = toolCards.remove(result.id());
                if (pane != null) {
                    renderToolResult(pane, result);
                }
                if (running) {
                    updateProgress("Generating...");
                }
            }
            case TimelineItem.Error error -> {
                failed = true;
                addMessageCard("Error", "", error.message(), "msg-card-error");
            }
            case TimelineItem.Finished end -> {
                stopTools();
                String status = end.cancelled() ? "Cancelled" : failed ? "Failed" : "Done";
                messagesContainer.getChildren().add(new Label(status + " - " + end.steps() + (end.steps() == 1 ? " step" : " steps")));
            }
        }
        streamingAssistantController = null;
        scrollToBottom();
    }

    private void subscribeToEvents() {
        facade.getEventBus().subscribe(HarnessEvent.TokenStreamed.class, event -> Platform.runLater(() -> {
            if (active(event.conversationId())) {
                assistantCard().appendBody(event.token());
                scrollToBottom();
            }
        }));

        facade.getEventBus().subscribeTimeline((chat, item) -> Platform.runLater(() -> {
            if (active(chat)) {
                render(item);
            }
        }));

        facade.getEventBus().subscribe(HarnessEvent.TokenUsageRecorded.class, event -> Platform.runLater(() -> {
            if (active(event.conversationId())) {
                usageLabel.setText(Math.round(event.totalTokens() * 100.0 / selectedModel.getContextWindow()) + "%");
            }
        }));
        facade.getEventBus().subscribe(HarnessEvent.ContextCompacted.class, event -> Platform.runLater(() -> {
            if (active(event.conversationId())) {
                updateProgress("Context compacted - Generating...");
            }
        }));
    }

    static void renderToolResult(TitledPane pane, TimelineItem.Result event) {
        String status = switch (event.status()) {
            case REJECTED -> "Rejected";
            case CANCELLED -> "Cancelled";
            case DONE -> "Done - " + event.duration() + " ms";
            case FAILED -> "Failed - " + event.duration() + " ms";
        };
        pane.setText(event.name() + " - " + status);
        if (event.status() == HarnessEvent.ToolStatus.REJECTED || event.status() == HarnessEvent.ToolStatus.CANCELLED) {
            pane.setExpanded(false);
            return;
        }
        if (event.status() == HarnessEvent.ToolStatus.FAILED && com.sqlai.harness.tools.WebSearchTool.NAME.equals(event.name())) {
            pane.setExpanded(true);
        }
        ((TextArea) pane.getContent()).appendText("\n\nResult\n" + event.output());
    }

    private CompletableFuture<ApprovalResponse> requestApprovalInUi(
            String approvalId,
            String toolName,
            String payload,
            RiskAssessment risk
    ) {
        CompletableFuture<ApprovalResponse> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                if (future.isDone() || !running || cancelButton.isDisabled()) {
                    future.complete(ApprovalResponse.reject("Run ended"));
                    return;
                }
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/agent/approval-card.fxml"));
                Node card = loader.load();
                ApprovalCardController controller = loader.getController();
                messagesContainer.getChildren().add(card);
                controller.configure(toolName, payload, risk, future);
                scrollToBottom();
            } catch (IOException e) {
                future.complete(ApprovalResponse.reject("Failed to load approval UI: " + e.getMessage()));
            }
        });
        return future;
    }

    private MessageItemController addMessageCard(String role, String meta, String body, String styleClass) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/agent/message-item.fxml"));
            Node node = loader.load();
            MessageItemController controller = loader.getController();
            controller.setContent(role, meta, body, styleClass);
            messagesContainer.getChildren().add(node);
            scrollToBottom();
            return controller;
        } catch (IOException e) {
            throw new IllegalStateException("Unable to render message", e);
        }
    }

    private boolean active(String id) {
        return currentConversation != null && id.equals(currentConversation.conversationId());
    }

    private void setRunningState(boolean running) {
        this.running = running;
        if (earlier != null) {
            earlier.setDisable(running);
        }
        boolean saved = savedConversation() != null;
        conversationSelector.setText(saved || running ? currentConversation.title() : "New Conversation");
        conversationSelector.setDisable(running);
        newChatButton.setDisable(running);
        settingsButton.setDisable(running);
        modelSelector.setDisable(running);
        modeSelector.setDisable(running);
        databaseSelector.setDisable(running);
        approvalSelector.setDisable(running);
        renameButton.setDisable(running || !saved);
        deleteButton.setDisable(running || !saved);
        sendButton.setVisible(!running);
        sendButton.setManaged(!running);
        cancelButton.setDisable(false);
        cancelButton.setVisible(running);
        cancelButton.setManaged(running);
    }

    private void scrollToBottom() {
        if (!restoring && !scrollScheduled) {
            scrollScheduled = true;
            Platform.runLater(() -> {
                scrollScheduled = false;
                if (restoring) {
                    return;
                }
                if (sentMessagePendingLayout) {
                    sentMessagePendingLayout = false;
                    messagesScrollPane.applyCss();
                    messagesScrollPane.layout();
                }
                messagesScrollPane.setVvalue(messagesScrollPane.getVmax());
            });
        }
    }
}
