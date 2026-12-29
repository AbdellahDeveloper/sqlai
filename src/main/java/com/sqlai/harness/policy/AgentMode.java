package com.sqlai.harness.policy;

public enum AgentMode {
    PLAN("Plan"),
    ACT("Act");

    private final String displayName;

    AgentMode(String displayName) {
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
