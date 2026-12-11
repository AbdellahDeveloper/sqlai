package com.sqlai.harness.ui;

import com.sqlai.harness.agents.AgentHarnessFacade;
import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.HarnessType;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;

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

    @FXML
    private ListView<HarnessConfig> harnessesListView;

    @FXML
    private TextField harnessNameField;

    @FXML
    private ComboBox<HarnessType> harnessTypeComboBox;

    @FXML
    private TextField harnessCommandField;

    @FXML
    private TextField harnessArgsField;

    @FXML
    private TextField harnessWorkDirField;

    @FXML
    private CheckBox harnessEnabledCheckBox;

    @FXML
    private Label harnessStatusLabel;

    private AgentHarnessFacade facade;
    private String editingModelId;
    private String editingHarnessId;
    private Runnable onChanged;

    @FXML
    private void initialize() {
        providerComboBox.setItems(FXCollections.observableArrayList(ModelProviderType.values()));
        providerComboBox.getSelectionModel().select(ModelProviderType.OPENAI);

        harnessTypeComboBox.setItems(FXCollections.observableArrayList(HarnessType.OPENCODE, HarnessType.CUSTOM_CLI));
        harnessTypeComboBox.getSelectionModel().select(HarnessType.OPENCODE);

        modelsListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) -> {
            if (selected != null) {
                populateModelForm(selected);
            }
        });

        harnessesListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, selected) -> {
            if (selected != null) {
                populateHarnessForm(selected);
            }
        });
    }

    public void setFacade(AgentHarnessFacade facade, Runnable onChanged) {
        this.facade = facade;
        this.onChanged = onChanged;
        refreshLists();
    }

    private void refreshLists() {
        if (facade == null) {
            return;
        }
        modelsListView.setItems(FXCollections.observableArrayList(facade.listModels()));
        harnessesListView.setItems(FXCollections.observableArrayList(facade.listHarnesses()));
    }

    private void populateModelForm(ModelConfig model) {
        editingModelId = model.getId();
        modelNameField.setText(model.getName());
        providerComboBox.getSelectionModel().select(model.getProvider());
        modelIdField.setText(model.getModelId());
        apiUrlField.setText(model.getApiUrl());
        apiKeyField.setText(model.getApiKey());
        contextWindowField.setText(String.valueOf(model.getContextWindow()));
        supportsToolsCheckBox.setSelected(model.isSupportsTools());
        defaultModelCheckBox.setSelected(model.isDefault());
        modelStatusLabel.setText("");
    }

    private void populateHarnessForm(HarnessConfig harness) {
        editingHarnessId = harness.getId();
        harnessNameField.setText(harness.getName());
        harnessTypeComboBox.getSelectionModel().select(harness.getType());
        harnessCommandField.setText(harness.getCommand());
        harnessArgsField.setText(harness.getDefaultArgs());
        harnessWorkDirField.setText(harness.getWorkingDirectory());
        harnessEnabledCheckBox.setSelected(harness.isEnabled());
        harnessStatusLabel.setText("");
    }

    @FXML
    private void handleNewModel() {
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

    @FXML
    private void handleSaveModel() {
        if (facade == null) {
            return;
        }
        String name = modelNameField.getText();
        String modelId = modelIdField.getText();
        if (name == null || name.isBlank() || modelId == null || modelId.isBlank()) {
            modelStatusLabel.setText("Name and Model ID are required");
            return;
        }

        int ctxWindow = 128000;
        try {
            ctxWindow = Integer.parseInt(contextWindowField.getText().trim());
        } catch (NumberFormatException ignored) {
        }

        ModelConfig config = ModelConfig.builder()
                .id(editingModelId)
                .name(name.trim())
                .provider(providerComboBox.getValue() != null ? providerComboBox.getValue() : ModelProviderType.OPENAI)
                .modelId(modelId.trim())
                .apiUrl(apiUrlField.getText() != null ? apiUrlField.getText().trim() : "")
                .apiKey(apiKeyField.getText() != null ? apiKeyField.getText().trim() : "")
                .contextWindow(ctxWindow)
                .supportsTools(supportsToolsCheckBox.isSelected())
                .isDefault(defaultModelCheckBox.isSelected())
                .build();

        facade.saveModel(config);
        editingModelId = config.getId();
        refreshLists();
        modelStatusLabel.setText("Saved (encrypted in index.db)");
        if (onChanged != null) {
            onChanged.run();
        }
    }

    @FXML
    private void handleDeleteModel() {
        ModelConfig selected = modelsListView.getSelectionModel().getSelectedItem();
        if (facade != null && selected != null) {
            facade.deleteModel(selected.getId());
            handleNewModel();
            refreshLists();
            if (onChanged != null) {
                onChanged.run();
            }
        }
    }

    @FXML
    private void handleNewHarness() {
        editingHarnessId = null;
        harnessesListView.getSelectionModel().clearSelection();
        harnessNameField.setText("OpenCode");
        harnessTypeComboBox.getSelectionModel().select(HarnessType.OPENCODE);
        harnessCommandField.setText("opencode");
        harnessArgsField.setText("run");
        harnessWorkDirField.clear();
        harnessEnabledCheckBox.setSelected(true);
        harnessStatusLabel.setText("");
    }

    @FXML
    private void handleSaveHarness() {
        if (facade == null) {
            return;
        }
        String name = harnessNameField.getText();
        String command = harnessCommandField.getText();
        if (name == null || name.isBlank() || command == null || command.isBlank()) {
            harnessStatusLabel.setText("Name and Command are required");
            return;
        }

        HarnessConfig config = HarnessConfig.builder()
                .id(editingHarnessId)
                .name(name.trim())
                .type(harnessTypeComboBox.getValue() != null ? harnessTypeComboBox.getValue() : HarnessType.OPENCODE)
                .command(command.trim())
                .defaultArgs(harnessArgsField.getText() != null ? harnessArgsField.getText().trim() : "")
                .workingDirectory(harnessWorkDirField.getText() != null ? harnessWorkDirField.getText().trim() : "")
                .enabled(harnessEnabledCheckBox.isSelected())
                .build();

        facade.saveHarness(config);
        editingHarnessId = config.getId();
        refreshLists();
        harnessStatusLabel.setText("Saved to index.db");
        if (onChanged != null) {
            onChanged.run();
        }
    }

    @FXML
    private void handleDeleteHarness() {
        HarnessConfig selected = harnessesListView.getSelectionModel().getSelectedItem();
        if (facade != null && selected != null) {
            facade.deleteHarness(selected.getId());
            handleNewHarness();
            refreshLists();
            if (onChanged != null) {
                onChanged.run();
            }
        }
    }
}
