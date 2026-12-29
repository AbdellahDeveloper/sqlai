package com.sqlai.harness.ui;

import static com.sqlai.core.logging.LogCategory.MODEL;
import static com.sqlai.core.logging.LogCategory.SEARCH;
import static com.sqlai.core.logging.LogCategory.APPROVAL;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.sqlai.harness.web.McpSearchProvider;
import com.sqlai.harness.web.McpSearchProvider.Engine;
import com.sqlai.harness.web.SearchSettings;
import com.sqlai.harness.agents.AgentHarnessFacade;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;

import com.sqlai.harness.model.ReasoningEffort;
import com.sqlai.harness.risk.CloudflareSettings.Credentials;
import com.sqlai.harness.risk.ClefFlashRiskClassifier;
import com.sqlai.harness.llm.ModelConnectionTest;
import com.sqlai.harness.llm.FreePiModel;
import com.sqlai.harness.llm.OllamaService;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextArea;
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

public class AgentSettingsController {

    @FXML
    private ListView<ModelConfig> modelsListView;

    @FXML
    private TextField modelNameField;

    @FXML
    private ComboBox<ModelProviderType> providerComboBox;

    @FXML
    private TextField modelIdField;

    @FXML
    private Label apiUrlLabel;

    @FXML
    private TextField apiUrlField;

    @FXML
    private PasswordField apiKeyField;

    @FXML
    private TextField contextWindowField;

    @FXML
    private CheckBox supportsToolsCheckBox;

    @FXML
    private CheckBox defaultModelCheckBox;

    @FXML
    private Label modelStatusLabel;

    @FXML private ComboBox<ReasoningEffort> effort;
    @FXML private TextField cloudAccount;
    @FXML private PasswordField cloudToken;
    @FXML private Label cloudStatus;
    @FXML private Label cloudSource;
    @FXML private Button testCloud;
    @FXML private Button resetCloud;
    @FXML private Button testModel;
    @FXML private javafx.scene.layout.VBox modelForm;
    @FXML private Button discoverOllama;

    @FXML private TextField modelSearch;
    @FXML private Button selectVisible;
    @FXML private Button clearChecked;
    @FXML private Button removeChecked;
    private final SavedModelSelection selection = new SavedModelSelection();
    @FXML private ComboBox<Engine> searchEngine;
    @FXML private Label searchHelp;
    @FXML private Label searchStatus;
    @FXML private TextField searchEndpoint;
    @FXML private TextField searchTool;
    @FXML private Button testSearch;
    private final SearchSettings web = new SearchSettings();
    private AgentHarnessFacade facade;
    private String editingModelId;
    private Runnable onChanged;

    @FXML
    private void initialize() {
        searchEngine.getItems().setAll(Engine.values());
        searchEngine.valueProperty().addListener((obs, old, engine) -> {
            searchStatus.setText("");
            searchEndpoint.setText(web.endpoint(engine));
            searchTool.setText(web.tool(engine));
            searchEndpoint.setDisable(!engine.configurable());
            searchTool.setDisable(engine != Engine.CUSTOM);
            searchHelp.setText(switch (engine) {
                case DUCKDUCKGO -> "Requires uvx. Testing or searching downloads and runs duckduckgo-mcp-server 0.8.0 locally.";
                case SEARXNG -> "Enter the Streamable HTTP endpoint of your SearXNG MCP server, not the SearXNG website.";
                case CUSTOM -> "Use a trusted Streamable HTTP server with a search tool taking a query string. Do not enter credentials.";
                default -> "Hosted MCP server. No account or API key required.";
            });
        });
        searchEngine.setValue(web.engine());
        effort.getItems().setAll(ReasoningEffort.values());
        effort.setValue(ReasoningEffort.DEFAULT);
        providerComboBox.setItems(FXCollections.observableArrayList(ModelProviderType.values()));
        providerComboBox.getSelectionModel().select(ModelProviderType.OPENAI);
        providerComboBox.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            apiUrlField.clear();
            apiKeyField.clear();
            effort.setValue(ReasoningEffort.DEFAULT);
            if (newVal == ModelProviderType.OLLAMA || oldVal == ModelProviderType.OLLAMA) {
                contextWindowField.setText(newVal == ModelProviderType.OLLAMA ? String.valueOf(OllamaService.DEFAULT_CONTEXT) : "128000");
            }
            updateProviderFields(newVal);
        });

        modelsListView.setItems(selection.visible());
        modelsListView.setCellFactory(view -> AgentWindowSize.wrap(view,
                new CheckBoxListCell<ModelConfig>(selection::checkedProperty) {
                    @Override
                    public void updateItem(ModelConfig item, boolean empty) {
                        super.updateItem(item, empty);
                        if (!empty && FreePiModel.shared(item)) {
                            setGraphic(null);
                            setText(item.getName());
                        }
                    }
                }));
        modelsListView.setPlaceholder(new Label("No matching models"));
        modelSearch.textProperty().addListener((obs, old, query) -> selection.search(query));
        var count = Bindings.size(selection.checkedIds());
        removeChecked.textProperty().bind(count.asString("(%d)"));
        removeChecked.disableProperty().bind(count.isEqualTo(0));
        clearChecked.disableProperty().bind(removeChecked.disableProperty());
        selectVisible.disableProperty().bind(Bindings.isEmpty(selection.removable()));
        modelsListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) -> {
            boolean shared = FreePiModel.shared(selected);
            modelForm.setVisible(!shared);
            modelForm.setManaged(!shared);
            if (shared) {
                modelStatusLabel.setText(selected.getName() + (selected.isDefault() ? " - Default" : "")
                        + "\nBuilt-in model. FreePI receives prompts and tool results.");
            } else if (selected != null) {
                populateModelForm(selected);
            } else if (FreePiModel.shared(oldVal)) {
                modelStatusLabel.setText("");
            }
        });
        updateProviderFields(ModelProviderType.OPENAI);
    }

    public void setFacade(AgentHarnessFacade facade, Runnable onChanged) {
        this.facade = facade;
        this.onChanged = onChanged;
        refreshCloudflare();
        refreshLists();
        selection.visible().stream().filter(ModelConfig::isDefault).findFirst()
                .ifPresent(modelsListView.getSelectionModel()::select);
    }

    private void refreshLists() {
        if (facade == null) {
            return;
        }
        selection.replace(facade.availableModels());
    }

    private void updateProviderFields(ModelProviderType provider) {
        boolean isCli = provider == ModelProviderType.OPENCODE || provider == ModelProviderType.ANTIGRAVITY;
        effort.setDisable(!isCli && provider != ModelProviderType.OPENAI && provider != ModelProviderType.OPENAI_COMPATIBLE);
        boolean ollama = provider == ModelProviderType.OLLAMA;
        apiKeyField.setPromptText(ollama ? "Optional for local Ollama" : "Encrypted with .security/.master.key");
        apiKeyField.setDisable(isCli);
        if (isCli) {
            apiUrlLabel.setText("CLI Command:");
            apiUrlField.setPromptText(provider == ModelProviderType.ANTIGRAVITY
                    ? "Optional (defaults to 'agy')"
                    : "Optional (defaults to 'opencode')");
        } else {
            apiUrlLabel.setText("API URL:");
            apiUrlField.setPromptText(ollama ? OllamaService.DEFAULT_URL
                    : provider == ModelProviderType.OPENAI_COMPATIBLE ? "Required" : "Optional");
        }
    }

    private void populateModelForm(ModelConfig model) {
        editingModelId = model.getId();
        modelNameField.setText(model.getName());
        providerComboBox.getSelectionModel().select(model.getProvider());
        effort.setValue(model.getReasoningEffort());
        modelIdField.setText(model.getModelId());
        apiUrlField.setText(model.getApiUrl());
        apiKeyField.setText(model.getApiKey());
        contextWindowField.setText(String.valueOf(model.getContextWindow()));
        supportsToolsCheckBox.setSelected(model.isSupportsTools());
        defaultModelCheckBox.setSelected(model.isDefault());
        modelStatusLabel.setText("");
        updateProviderFields(model.getProvider());
    }

    @FXML
    private void handleNewModel() {
        effort.setValue(ReasoningEffort.DEFAULT);
        editingModelId = null;
        modelsListView.getSelectionModel().clearSelection();
        modelNameField.clear();
        providerComboBox.getSelectionModel().select(ModelProviderType.OPENAI);
        modelIdField.clear();
        apiUrlField.clear();
        apiKeyField.clear();
        contextWindowField.setText("128000");
        supportsToolsCheckBox.setSelected(true);
        defaultModelCheckBox.setSelected(false);
        modelStatusLabel.setText("");
    }

    private ModelConfig readModel() {
        String name = modelNameField.getText();
        String modelId = modelIdField.getText();
        boolean ollama = providerComboBox.getValue() == ModelProviderType.OLLAMA;
        if (ollama && (name == null || name.isBlank())) name = modelId;
        if (name == null || name.isBlank() || modelId == null || modelId.isBlank()) {
            modelStatusLabel.setText("Name and Model ID are required");
            return null;
        }

        if (providerComboBox.getValue() == ModelProviderType.OPENAI_COMPATIBLE && apiUrlField.getText().isBlank()) {
            modelStatusLabel.setText("Enter the compatible API endpoint");
            return null;
        }
        String endpoint = apiUrlField.getText() == null ? "" : apiUrlField.getText().strip();
        if (ollama) {
            try {
                endpoint = OllamaService.baseUrl(endpoint);
            } catch (IllegalArgumentException e) {
                modelStatusLabel.setText("Enter an HTTP or HTTPS Ollama server URL.");
                return null;
            }
        }
        int ctxWindow;
        try {
            ctxWindow = Integer.parseInt(contextWindowField.getText().trim());
            if (ctxWindow < 1) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ignored) {
            modelStatusLabel.setText("Enter a positive context size");
            return null;
        }

        return ModelConfig.builder()
                .reasoningEffort(effort.isDisabled() ? ReasoningEffort.DEFAULT : effort.getValue())
                .id(editingModelId)
                .name(name.trim())
                .provider(providerComboBox.getValue() != null ? providerComboBox.getValue() : ModelProviderType.OPENAI)
                .modelId(modelId.trim())
                .apiUrl(endpoint)
                .apiKey(!apiKeyField.isDisabled() && apiKeyField.getText() != null ? apiKeyField.getText().trim() : "")
                .contextWindow(ctxWindow)
                .supportsTools(supportsToolsCheckBox.isSelected())
                .isDefault(defaultModelCheckBox.isSelected())
                .build();
    }

    @FXML
    private void handleTestModel() {
        var model = readModel();
        if (model == null) {
            return;
        }
        testModel.setDisable(true);
        modelStatusLabel.setText("Testing model...");
        new ModelConnectionTest().check(model).whenComplete((v, error) -> Platform.runLater(() -> {
            testModel.setDisable(false);
            String status = "Model responded";
            if (error != null) {
                status = error instanceof IllegalStateException && (model.getProvider() == ModelProviderType.OPENCODE
                        || model.getProvider() == ModelProviderType.ANTIGRAVITY)
                        ? error.getMessage() : "Test failed. Check endpoint, credentials and model ID.";
            }
            if (error != null && model.getProvider() == ModelProviderType.OLLAMA) {
                status = OllamaService.failure(error);
            }
            if (error == null) {
                MODEL.success("Model test passed", model.getProvider().toString());
            } else {
                MODEL.error("Model connection test failed", error);
            }
            modelStatusLabel.setText(status);
        }));
    }

    @FXML
    private void handleSaveModel() {
        var config = readModel();
        if (config == null) {
            return;
        }
        facade.saveModel(config);
        MODEL.success("Model settings saved", config.getProvider().toString());
        editingModelId = config.getId();
        refreshLists();
        modelStatusLabel.setText("Saved (encrypted in index.db)");
        if (onChanged != null) {
            onChanged.run();
        }
    }

    @FXML
    private void handleSelectVisible() {
        selection.selectVisible();
    }

    @FXML
    private void handleClearChecked() {
        selection.clear();
    }

    @FXML
    private void handleRemoveChecked() {
        var selected = selection.selected();
        if (selected.isEmpty() || facade == null) {
            return;
        }
        var ids = selected.stream().map(ModelConfig::getId).toList();
        var confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.initOwner(modelsListView.getScene().getWindow());
        confirm.setTitle("Remove saved models");
        confirm.setHeaderText("Remove " + selected.size() + (selected.size() == 1 ? " saved model?" : " saved models?"));
        var names = new TextArea(selected.stream().map(model -> model.getName() + " - " + model.getModelId()
                + " (" + model.getProvider() + ")" + (model.isDefault() ? " - Default" : ""))
                .collect(java.util.stream.Collectors.joining("\n")));
        names.setEditable(false);
        names.setPrefRowCount(Math.min(selected.size() + 1, 10));
        names.setWrapText(true);
        confirm.getDialogPane().setContent(names);
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        try {
            facade.deleteModels(ids);
            MODEL.info("Removed saved models", "Count - " + ids.size());
        } catch (RuntimeException error) {
            MODEL.error("Could not remove selected models", error);
            modelStatusLabel.setText("Could not remove the selected models.");
            return;
        }
        if (editingModelId != null && ids.contains(editingModelId)) {
            handleNewModel();
        }
        refreshLists();
        modelStatusLabel.setText("Removed " + ids.size() + (ids.size() == 1 ? " model" : " models"));
        if (onChanged != null) {
            onChanged.run();
        }
    }

    @FXML
    private void handleDiscoverAntigravity() {
        discoverModels(ModelProviderType.ANTIGRAVITY);
    }

    @FXML
    private void handleDiscoverOpenCode() {
        discoverModels(ModelProviderType.OPENCODE);
    }

    @FXML
    private void handleDiscoverOllama() {
        discoverModels(ModelProviderType.OLLAMA);
    }

    private void discoverModels(ModelProviderType provider) {
        String label = provider.getDisplayName();
        if (facade == null) {
            return;
        }
        boolean ollama = provider == ModelProviderType.OLLAMA;
        String key = ollama && providerComboBox.getValue() == provider ? apiKeyField.getText() : "";
        if (ollama) discoverOllama.setDisable(true);
        String endpoint = providerComboBox.getValue() == provider && apiUrlField.getText() != null
                ? apiUrlField.getText().trim()
                : "";
        modelStatusLabel.setText("Discovering " + label + " models...");
        CompletableFuture.supplyAsync(() -> facade.discoverAndImportModels(provider, endpoint, key))
                .whenComplete((imported, ex) -> Platform.runLater(() -> {
                    if (ollama) discoverOllama.setDisable(false);
                    if (ex != null) {
                        MODEL.error("Model discovery failed", ex);
                        if (ollama) {
                            modelStatusLabel.setText(ex.getCause() instanceof IllegalStateException failure
                                    ? failure.getMessage() : "Check the Ollama server URL.");
                            return;
                        }
                        modelStatusLabel.setText("Discovery failed: " + ex.getMessage());
                        return;
                    }
                    refreshLists();
                    if (imported.isEmpty()) {
                        modelStatusLabel.setText(ollama ? "No new local chat models. Check ollama list or run ollama pull <model>."
                                : "No new " + label + " models found");
                    } else {
                        MODEL.success("Models imported", label + " - " + imported.size());
                        modelStatusLabel.setText("Imported " + imported.size() + " " + label + " model(s)");
                        if (onChanged != null) {
                            onChanged.run();
                        }
                    }
                }));
    }

    @FXML
    private void saveSearchProvider() {
        try {
            web.save(searchEngine.getValue(), searchEndpoint.getText(), searchTool.getText());
            SEARCH.success("Search provider saved");
            searchStatus.setText("Saved " + searchEngine.getValue());
        } catch (IllegalArgumentException e) {
            searchStatus.setText("Check the keyless MCP endpoint and tool name.");
        }
    }

    @FXML
    private void testSearchProvider() {
        var engine = searchEngine.getValue();
        String url = searchEndpoint.getText();
        String tool = searchTool.getText();
        testSearch.setDisable(true);
        searchStatus.setText("Checking " + engine + "...");
        CompletableFuture.supplyAsync(() -> {
            try {
                new McpSearchProvider(engine, url, tool).test();
                SEARCH.success("Search tool available", engine.toString());
                return engine + " search tool found. Search quotas may still apply.";
            } catch (Exception e) {
                SEARCH.error("Search provider test failed", e);
                return engine + " unavailable. Check the endpoint or local installation.";
            }
        }).thenAccept(status -> Platform.runLater(() -> {
            testSearch.setDisable(false);
            searchStatus.setText(status);
        }));
    }

    @FXML
    private void openCloudflare() {
        try {
            java.awt.Desktop.getDesktop().browse(java.net.URI.create("https://dash.cloudflare.com/?to=/:account/ai/workers-ai"));
        } catch (java.io.IOException | UnsupportedOperationException | SecurityException error) {
            cloudStatus.setText("Could not open the browser. Visit dash.cloudflare.com.");
        }
    }

    private void refreshCloudflare() {
        cloudAccount.clear();
        cloudToken.clear();
        var settings = facade.cloudflare();
        resetCloud.setVisible(settings.hasOverride());
        resetCloud.setManaged(resetCloud.isVisible());
        try {
            cloudSource.setText(settings.resolve().isEmpty() ? "Using local checks only."
                    : settings.hasOverride() ? "Using your personal token." : "Currently using the free default token.");
        } catch (Exception e) {
            APPROVAL.error("Could not load Clef Flash credentials", e);
            cloudSource.setText("Credentials unavailable. Replace or reset them.");
        }
    }

    private Credentials enteredCredentials() {
        return new Credentials(cloudAccount.getText().trim(), cloudToken.getText().trim());
    }

    @FXML
    private void saveCloudflare() {
        try {
            facade.cloudflare().save(enteredCredentials());
            facade.clearSessionApprovals();
            refreshCloudflare();
            APPROVAL.success("Personal Clef Flash settings saved");
            cloudStatus.setText("");
        } catch (Exception e) {
            APPROVAL.error("Could not save Clef Flash credentials", e);
            cloudStatus.setText("Could not save credentials. Check both fields and storage permissions.");
        }
    }

    @FXML
    private void resetCloudflare() {
        try {
            facade.cloudflare().reset();
            facade.clearSessionApprovals();
            refreshCloudflare();
            APPROVAL.info("Personal Clef Flash settings removed");
            cloudStatus.setText("");
        } catch (Exception e) {
            APPROVAL.error("Could not clear Clef Flash credentials", e);
            cloudStatus.setText("Could not clear saved credentials");
        }
    }

    @FXML
    private void testCloudflare() {
        Credentials pair;
        try {
            pair = cloudAccount.getText().isBlank() && cloudToken.getText().isBlank()
                    ? facade.cloudflare().resolve().orElseThrow() : enteredCredentials();
        } catch (Exception e) {
            cloudStatus.setText("Enter a valid account ID and token");
            return;
        }
        testCloud.setDisable(true);
        cloudStatus.setText("Testing Clef Flash...");
        CompletableFuture.supplyAsync(() -> {
            try {
                var rating = new ClefFlashRiskClassifier(facade.cloudflare()).check(pair, "SELECT 1");
                APPROVAL.success("Clef Flash connection test passed", "Risk rating - " + rating);
                return "Connected. Clef Flash rated SELECT 1 as " + rating;
            } catch (Exception e) {
                APPROVAL.error("Clef Flash connection test failed", e);
                return "Test failed. Check the account, token, Workers AI access and network.";
            }
        }).thenAccept(status -> Platform.runLater(() -> {
            testCloud.setDisable(false);
            cloudStatus.setText(status);
        }));
    }
}
