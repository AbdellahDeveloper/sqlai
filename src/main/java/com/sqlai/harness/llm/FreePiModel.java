package com.sqlai.harness.llm;

import com.sqlai.harness.ProviderEnvironment;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class FreePiModel {
    private static final String ID = "builtin-freepi";
    private static final String MODEL = "deepseek-v4.1-flash";
    private static final String URL = "https://inference.freepi.ai/v1";

    private FreePiModel() {}

    public static boolean shared(ModelConfig model) {
        return model != null && ID.equals(model.getId());
    }

    public static List<ModelConfig> available(List<ModelConfig> personal) {
        return available(personal, new ProviderEnvironment(Path.of("."), System.getenv()));
    }

    static List<ModelConfig> available(List<ModelConfig> personal, ProviderEnvironment environment) {
        var models = new ArrayList<>(personal);
        try {
            resolve(environment).ifPresent(model -> {
                boolean useDefault = personal.stream().noneMatch(ModelConfig::isDefault);
                models.addFirst(model.toBuilder().isDefault(useDefault).build());
            });
        } catch (IOException | IllegalArgumentException e) {
            com.sqlai.core.logging.LogCategory.MODEL.warning("Could not load FreePI", "Check the shared model configuration");
        }
        return List.copyOf(models);
    }

    static Optional<ModelConfig> resolve(ProviderEnvironment environment) throws IOException {
        var values = environment.read("FREEPI_API_KEY", "FREEPI_MODEL", "FREEPI_BASE_URL");
        String key = values.getProperty("FREEPI_API_KEY", "").strip();
        if (key.isEmpty()) return Optional.empty();
        String model = values.getProperty("FREEPI_MODEL", MODEL).strip();
        String url = values.getProperty("FREEPI_BASE_URL", URL).strip();
        if (!URL.equals(url) || model.isBlank()) throw new IllegalArgumentException("Invalid FreePI configuration");
        String name = MODEL.equals(model) ? "DeepSeek V4.1 Flash" : model;
        return Optional.of(ModelConfig.builder().id(ID).name(name + " - FreePI (Free)")
                .provider(ModelProviderType.OPENAI_COMPATIBLE).apiUrl(url).modelId(model)
                .apiKey(key).supportsTools(true).build());
    }

    public static String failure(Throwable cause) {
        for (Throwable error = cause; error != null; error = error.getCause()) {
            String message = String.valueOf(error.getMessage()).toLowerCase(java.util.Locale.ROOT);
            if (message.contains("429") || message.contains("quota") || message.contains("rate limit")) {
                return "FreePI shared quota reached. Try again later or select a personal model in Settings.";
            }
        }
        return "The shared FreePI model is unavailable. Retry or select a personal model in Settings.";
    }
}
