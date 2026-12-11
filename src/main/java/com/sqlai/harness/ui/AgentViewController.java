package com.sqlai.harness.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.sqlai.core.db.dto.ConnectionConfig;
import com.sqlai.core.project.model.Project;
import com.sqlai.core.project.resolver.DefaultProjectPathResolver;
import com.sqlai.harness.agents.AgentHarnessFacade;
import com.sqlai.harness.events.HarnessEvent;
import com.sqlai.harness.model.ConversationRecord;
import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;
import com.sqlai.harness.model.MessageRecord;
import com.sqlai.harness.model.MessageType;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.policy.AgentMode;
import com.sqlai.harness.policy.ApprovalResponse;
import com.sqlai.harness.risk.RiskAssessment;
import com.sqlai.harness.tools.EditorBridge;
import com.sqlai.harness.tools.ToolExecutionContext;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

public class AgentViewController {

    @FXML
    private ComboBox<ConversationRecord> conversationSelector;

    @FXML
    private ScrollPane messagesScrollPane;

    @FXML
    private VBox messagesContainer;

    @FXML
    private TextArea promptInput;

    @FXML
    private ComboBox<AgentMode> modeSelector;

    @FXML
    private ComboBox<HarnessConfig> harnessSelector;

    @FXML
    private ComboBox<ModelConfig> modelSelector;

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

    @FXML
    private void initialize() {
        modeSelector.setItems(FXCollections.observableArrayList(AgentMode.PLAN, AgentMode.ACT));
        modeSelector.getSelectionModel().select(AgentMode.PLAN);

        harnessSelector.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            boolean isBuiltIn = newVal == null || newVal.getType() == HarnessType.LANGCHAIN4J;
            modelSelector.setDisable(!isBuiltIn);
        });

        promptInput.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER && !event.isShiftDown()) {
                event.consume();
                handleSend();
            }
        });

        conversationSelector.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) -> {
            if (selected != null && (currentConversation == null || !selected.conversationId().equals(currentConversation.conversationId()))) {
                loadConversation(selected);
            }
        });

        subscribeToEvents();
        refreshSelectors();
        startNewConversationObject();
    }

    public void setProjectContext(Project project, ConnectionConfig connectionConfig, EditorBridge editorBridge) {
        this.project = project;
        this.connectionConfig = connectionConfig;
        this.editorBridge = editorBridge;
        if (project != null) {
            this.projectDbPath = pathResolver.resolveDatabasePath(project.getName());
            this.projectRoot = pathResolver.resolveProjectDirectory(project.getName());
            refreshConversations();
        }
    }

    public void refreshSelectors() {
        ModelConfig prevModel = modelSelector.getValue();
        List<ModelConfig> models = facade.listModels();
        modelSelector.setItems(FXCollections.observableArrayList(models));
        if (prevModel != null) {
            models.stream().filter(m -> m.getId().equals(prevModel.getId())).findFirst()
                    .ifPresentOrElse(m -> modelSelector.getSelectionModel().select(m), this::selectDefaultModel);
        } else {
            selectDefaultModel();
        }

        HarnessConfig prevHarness = harnessSelector.getValue();
        List<HarnessConfig> harnesses = new ArrayList<>();
        harnesses.add(AgentHarnessFacade.builtInHarness());
        facade.listHarnesses().stream().filter(HarnessConfig::isEnabled).forEach(harnesses::add);
        harnessSelector.setItems(FXCollections.observableArrayList(harnesses));
        if (prevHarness != null) {
            harnesses.stream().filter(h -> h.getId().equals(prevHarness.getId())).findFirst()
                    .ifPresentOrElse(h -> harnessSelector.getSelectionModel().select(h), () -> harnessSelector.getSelectionModel().selectFirst());
        } else {
            harnessSelector.getSelectionModel().selectFirst();
        }
    }

    private void selectDefaultModel() {
        facade.findDefaultModel().ifPresent(m -> modelSelector.getSelectionModel().select(m));
    }

    private void refreshConversations() {
        if (projectDbPath == null) {
            return;
        }
        List<ConversationRecord> convs = facade.listConversations(projectDbPath);
        conversationSelector.setItems(FXCollections.observableArrayList(convs));
    }

    private void loadConversation(ConversationRecord conversation) {
        this.currentConversation = conversation;
        messagesContainer.getChildren().clear();
        if (projectDbPath == null) {
            return;
        }
        for (MessageRecord msg : facade.listMessages(projectDbPath, conversation.conversationId())) {
            String role = msg.type() == MessageType.USER ? "You" : "Assistant";
            String style = msg.type() == MessageType.USER ? "msg-card-user" : "msg-card-assistant";
            addMessageCard(role, "", msg.content(), style);
        }
    }

    private void startNewConversationObject() {
        AgentMode mode = modeSelector.getValue() != null ? modeSelector.getValue() : AgentMode.PLAN;
        String modelId = modelSelector.getValue() != null ? modelSelector.getValue().getId() : null;
        String harnessId = harnessSelector.getValue() != null ? harnessSelector.getValue().getId() : null;
        currentConversation = ConversationRecord.create("New Chat", mode.name(), modelId, harnessId);
        messagesContainer.getChildren().clear();
        streamingAssistantController = null;
    }

    @FXML
    private void handleNewChat() {
        conversationSelector.getSelectionModel().clearSelection();
        startNewConversationObject();
    }

    @FXML
    private void handleSend() {
        String prompt = promptInput.getText();
        if (prompt == null || prompt.isBlank()) {
            return;
        }

        HarnessConfig harness = harnessSelector.getValue() != null
                ? harnessSelector.getValue()
                : AgentHarnessFacade.builtInHarness();
        ModelConfig model = modelSelector.getValue();

        if (harness.getType() == HarnessType.LANGCHAIN4J && model == null) {
            addMessageCard("System", "Configuration", "Please add and select a model in Settings first.", "msg-card-error");
            return;
        }

        if (currentConversation == null) {
            startNewConversationObject();
        }
        if ("New Chat".equals(currentConversation.title())) {
            String title = prompt.trim().length() > 40 ? prompt.trim().substring(0, 40) + "..." : prompt.trim();
            currentConversation = new ConversationRecord(
                    currentConversation.conversationId(),
                    title,
                    modeSelector.getValue().name(),
                    model != null ? model.getId() : null,
                    harness.getId(),
                    currentConversation.createdAt()
            );
        }

        promptInput.clear();
        addMessageCard("You", modeSelector.getValue().getDisplayName(), prompt, "msg-card-user");
        streamingAssistantController = addMessageCard("Assistant", "Streaming...", "", "msg-card-assistant");
        setRunningState(true);

        String dbType = project != null ? project.getDbType() : null;
        ToolExecutionContext context = new ToolExecutionContext(dbType, connectionConfig, projectRoot, editorBridge, 200, 30);

        facade.sendMessage(
                projectDbPath,
                currentConversation,
                prompt,
                modeSelector.getValue(),
                model,
                harness,
                context,
                this::requestApprovalInUi
        ).whenComplete((v, ex) -> Platform.runLater(() -> {
            setRunningState(false);
            refreshConversations();
        }));
    }

    @FXML
    private void handleCancel() {
        facade.cancelCurrentRun();
    }

    @FXML
    private void handleOpenSettings() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/agent/agent-settings-dialog.fxml"));
            Parent root = loader.load();
            AgentSettingsController controller = loader.getController();
            controller.setFacade(facade, this::refreshSelectors);

            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            if (sendButton.getScene() != null && sendButton.getScene().getWindow() != null) {
                stage.initOwner(sendButton.getScene().getWindow());
            }
            stage.setTitle("Agent Settings - Models & Harnesses");
            stage.setScene(new Scene(root));
            stage.showAndWait();
        } catch (IOException e) {
            addMessageCard("System", "Error", "Failed to open settings: " + e.getMessage(), "msg-card-error");
        }
    }

    private void subscribeToEvents() {
        facade.getEventBus().subscribe(HarnessEvent.TokenStreamed.class, event -> Platform.runLater(() -> {
            if (currentConversation != null && event.conversationId().equals(currentConversation.conversationId())) {
                if (streamingAssistantController == null) {
                    streamingAssistantController = addMessageCard("Assistant", "", "", "msg-card-assistant");
                }
                streamingAssistantController.appendBody(event.token());
                scrollToBottom();
            }
        }));

        facade.getEventBus().subscribe(HarnessEvent.AssistantCompleted.class, event -> Platform.runLater(() -> {
            if (currentConversation != null && event.conversationId().equals(currentConversation.conversationId())) {
                if (streamingAssistantController != null) {
                    streamingAssistantController.setMeta("Done");
                }
                streamingAssistantController = null;
                scrollToBottom();
            }
        }));

        facade.getEventBus().subscribe(HarnessEvent.ToolCallRequested.class, event -> Platform.runLater(() -> {
            if (currentConversation != null && event.conversationId().equals(currentConversation.conversationId())) {
                addMessageCard("Tool: " + event.toolName(), "Running", event.argumentsJson(), "msg-card-tool");
            }
        }));

        facade.getEventBus().subscribe(HarnessEvent.ToolCallCompleted.class, event -> Platform.runLater(() -> {
            if (currentConversation != null && event.conversationId().equals(currentConversation.conversationId())) {
                String preview = event.result() != null && event.result().length() > 300
                        ? event.result().substring(0, 300) + "..."
                        : event.result();
                addMessageCard("Result: " + event.toolName(), event.durationMs() + " ms", preview, "msg-card-tool");
            }
        }));

        facade.getEventBus().subscribe(HarnessEvent.AgentError.class, event -> Platform.runLater(() -> {
            if (currentConversation != null && event.conversationId().equals(currentConversation.conversationId())) {
                addMessageCard("Error", "", event.message(), "msg-card-error");
            }
        }));

        facade.getEventBus().subscribe(HarnessEvent.RunFinished.class, event -> Platform.runLater(() -> {
            setRunningState(false);
            streamingAssistantController = null;
        }));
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
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/agent/approval-card.fxml"));
                Node card = loader.load();
                ApprovalCardController controller = loader.getController();
                controller.configure(toolName, payload, risk, future);
                messagesContainer.getChildren().add(card);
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
            return null;
        }
    }

    private void setRunningState(boolean running) {
        sendButton.setVisible(!running);
        sendButton.setManaged(!running);
        cancelButton.setVisible(running);
        cancelButton.setManaged(running);
    }

    private void scrollToBottom() {
        Platform.runLater(() -> messagesScrollPane.setVvalue(1.0));
    }
}
