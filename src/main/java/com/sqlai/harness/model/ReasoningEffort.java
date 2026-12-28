package com.sqlai.harness.model;

public enum ReasoningEffort {
    DEFAULT("Provider default", ""),
    LOW("Low", "low"),
    MEDIUM("Medium", "medium"),
    HIGH("High", "high"),
    EXTRA_HIGH("Extra High", "xhigh"),
    MAX("Max", "max");

    private final String displayName;
    private final String cliValue;

    ReasoningEffort(String displayName, String cliValue) {
        this.displayName = displayName;
        this.cliValue = cliValue;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCliValue() {
        return cliValue;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
