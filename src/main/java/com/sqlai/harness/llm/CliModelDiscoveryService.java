package com.sqlai.harness.llm;

import java.util.ArrayList;
import java.util.List;

import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;

public class CliModelDiscoveryService {

    public List<ModelConfig> discoverAntigravityModels(String command) {
        String exe = (command != null && !command.isBlank()) ? command.trim() : "agy";
        List<String> lines = runCommand(List.of(exe, "models"), 30);
        List<ModelConfig> models = new ArrayList<>();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("Fetching ")) {
                continue;
            }
            String[] parts = trimmed.split("\\t+", 2);
            String modelId = parts[0].trim();
            if (modelId.isEmpty() || modelId.contains(" ")) {
                continue;
            }
            String displayName = parts.length > 1 && !parts[1].isBlank() ? parts[1].trim() : modelId;
            models.add(ModelConfig.builder()
                    .name(displayName)
                    .provider(ModelProviderType.ANTIGRAVITY)
                    .modelId(modelId)
                    .apiUrl(exe.equals("agy") ? "" : exe)
                    .supportsTools(true)
                    .build());
        }
        return models;
    }

    public List<ModelConfig> discoverOpenCodeModels(String command) {
        String exe = (command != null && !command.isBlank()) ? command.trim() : "opencode";
        List<String> lines = runCommand(List.of(exe, "models", "--standalone"), 45);
        List<ModelConfig> models = new ArrayList<>();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()
                    || trimmed.startsWith("Fetching ")
                    || trimmed.startsWith("timestamp=")
                    || trimmed.startsWith("level=")
                    || trimmed.startsWith("Error")) {
                continue;
            }
            if (!trimmed.contains("/") || trimmed.contains(" ")) {
                continue;
            }
            models.add(ModelConfig.builder()
                    .name(trimmed)
                    .provider(ModelProviderType.OPENCODE)
                    .modelId(trimmed)
                    .apiUrl(exe.equals("opencode") ? "" : exe)
                    .supportsTools(true)
                    .build());
        }
        return models;
    }

    private List<String> runCommand(List<String> command, int timeoutSeconds) {
        List<String> lines = new ArrayList<>();
        new CliProcess().run(command, builder -> { }, "", timeoutSeconds, lines::add);
        return lines;
    }
}
