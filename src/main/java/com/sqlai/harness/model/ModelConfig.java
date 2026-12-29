package com.sqlai.harness.model;

import java.util.Objects;
import java.util.UUID;

public final class ModelConfig {

    private final String id;
    private final String name;
    private final ModelProviderType provider;
    private final String modelId;
    private final String apiUrl;
    private final String apiKey;
    private final int contextWindow;
    private final boolean supportsTools;
    private final boolean isDefault;
    private final ReasoningEffort reasoningEffort;

    private ModelConfig(Builder builder) {
        this.id = builder.id;
        this.name = Objects.requireNonNull(builder.name, "Model name cannot be null");
        this.provider = Objects.requireNonNull(builder.provider, "Provider cannot be null");
        this.modelId = Objects.requireNonNull(builder.modelId, "Model ID cannot be null");
        this.apiUrl = builder.apiUrl != null ? builder.apiUrl : "";
        this.apiKey = builder.apiKey != null ? builder.apiKey : "";
        this.contextWindow = builder.contextWindow > 0 ? builder.contextWindow : 128000;
        this.supportsTools = builder.supportsTools;
        this.isDefault = builder.isDefault;
        this.reasoningEffort = builder.reasoningEffort != null ? builder.reasoningEffort : ReasoningEffort.DEFAULT;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder()
                .id(id)
                .name(name)
                .provider(provider)
                .modelId(modelId)
                .apiUrl(apiUrl)
                .apiKey(apiKey)
                .contextWindow(contextWindow)
                .supportsTools(supportsTools)
                .isDefault(isDefault)
                .reasoningEffort(reasoningEffort);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public ModelProviderType getProvider() {
        return provider;
    }

    public String getModelId() {
        return modelId;
    }

    public String getApiUrl() {
        return apiUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public int getContextWindow() {
        return contextWindow;
    }

    public boolean isSupportsTools() {
        return supportsTools;
    }

    public boolean isDefault() {
        return isDefault;
    }

    public ReasoningEffort getReasoningEffort() {
        return reasoningEffort;
    }

    public boolean matchesSearch(String query) {
        String searchable = name + " " + modelId + " " + provider.getDisplayName() + " " + provider.name();
        return searchable.toLowerCase(java.util.Locale.ROOT).contains(query.strip().toLowerCase(java.util.Locale.ROOT));
    }

    public String getDisplayIdentifier() {
        if (provider == ModelProviderType.OPENCODE) {
            return modelId.startsWith("opencode/") ? modelId : "opencode/" + modelId;
        }
        if (provider == ModelProviderType.ANTIGRAVITY) {
            return modelId.startsWith("antigravity/") ? modelId : "antigravity/" + modelId;
        }
        return (name != null && !name.isBlank()) ? name : modelId;
    }

    @Override
    public String toString() {
        return getDisplayIdentifier() + " (" + provider.getDisplayName() + ")";
    }

    public static final class Builder {
        private String id = UUID.randomUUID().toString();
        private String name;
        private ModelProviderType provider = ModelProviderType.OPENAI;
        private String modelId;
        private String apiUrl = "";
        private String apiKey = "";
        private int contextWindow = 128000;
        private boolean supportsTools = true;
        private boolean isDefault = false;
        private ReasoningEffort reasoningEffort = ReasoningEffort.DEFAULT;

        public Builder id(String id) {
            if (id != null && !id.isBlank()) {
                this.id = id;
            }
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder provider(ModelProviderType provider) {
            this.provider = provider;
            return this;
        }

        public Builder modelId(String modelId) {
            this.modelId = modelId;
            return this;
        }

        public Builder apiUrl(String apiUrl) {
            this.apiUrl = apiUrl;
            return this;
        }

        public Builder apiKey(String apiKey) {
            this.apiKey = apiKey;
            return this;
        }

        public Builder contextWindow(int contextWindow) {
            this.contextWindow = contextWindow;
            return this;
        }

        public Builder supportsTools(boolean supportsTools) {
            this.supportsTools = supportsTools;
            return this;
        }

        public Builder isDefault(boolean isDefault) {
            this.isDefault = isDefault;
            return this;
        }

        public Builder reasoningEffort(ReasoningEffort reasoningEffort) {
            this.reasoningEffort = reasoningEffort;
            return this;
        }

        public ModelConfig build() {
            return new ModelConfig(this);
        }
    }
}
