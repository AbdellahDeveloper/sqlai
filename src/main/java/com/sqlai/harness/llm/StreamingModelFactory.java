package com.sqlai.harness.llm;

import java.time.Duration;
import java.util.Objects;

import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;

import dev.langchain4j.model.anthropic.AnthropicStreamingChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiStreamingChatModel;
import dev.langchain4j.model.ollama.OllamaStreamingChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;

public class StreamingModelFactory {

    public StreamingChatModel create(ModelConfig config) {
        Objects.requireNonNull(config, "ModelConfig cannot be null");
        ModelProviderType provider = config.getProvider();
        Duration timeout = Duration.ofSeconds(120);

        return switch (provider) {
            case OPENAI, OPENAI_COMPATIBLE -> {
                var builder = OpenAiStreamingChatModel.builder()
                        .apiKey(provider == ModelProviderType.OPENAI_COMPATIBLE && config.getApiKey().isBlank()
                                ? "not-needed" : config.getApiKey())
                        .modelName(config.getModelId())
                        .timeout(timeout);
                if (!config.getApiUrl().isBlank()) {
                    builder.baseUrl(config.getApiUrl().trim());
                }
                if (config.getReasoningEffort() != com.sqlai.harness.model.ReasoningEffort.DEFAULT) {
                    builder.reasoningEffort(config.getReasoningEffort().getCliValue());
                }
                yield builder.build();
            }
            case ANTHROPIC -> AnthropicStreamingChatModel.builder()
                    .apiKey(config.getApiKey())
                    .modelName(config.getModelId())
                    .timeout(timeout)
                    .build();
            case GOOGLE_GEMINI -> GoogleAiGeminiStreamingChatModel.builder()
                    .apiKey(config.getApiKey())
                    .modelName(config.getModelId())
                    .timeout(timeout)
                    .build();
            case OLLAMA -> {
                String baseUrl = (config.getApiUrl() != null && !config.getApiUrl().isBlank())
                        ? config.getApiUrl().trim()
                        : "http://localhost:11434";
                yield OllamaStreamingChatModel.builder()
                        .baseUrl(baseUrl)
                        .modelName(config.getModelId())
                        .timeout(timeout)
                        .build();
            }
            case OPENCODE -> new OpenCodeCliStreamingChatModel(config);
            case ANTIGRAVITY -> new AntigravityCliStreamingChatModel(config);
        };
    }
}
