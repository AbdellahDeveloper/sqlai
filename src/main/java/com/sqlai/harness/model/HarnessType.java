package com.sqlai.harness.model;

public enum HarnessType {
    LANGCHAIN4J("Built-in (LangChain4j)"),
    OPENCODE("OpenCode CLI"),
    ANTIGRAVITY("Antigravity CLI"),
    CUSTOM_CLI("Custom CLI");

    private final String displayName;

    HarnessType(String displayName) {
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
