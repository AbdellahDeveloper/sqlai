package com.sqlai.harness.model;

public enum ModelProviderType {
    OPENAI("OpenAI"),
    OPENAI_COMPATIBLE("OpenAI Compatible"),
    ANTHROPIC("Anthropic"),
    GOOGLE_GEMINI("Google Gemini"),
    OLLAMA("Ollama"),
    OPENCODE("OpenCode CLI"),
    ANTIGRAVITY("Antigravity CLI");

    private final String displayName;

    ModelProviderType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
