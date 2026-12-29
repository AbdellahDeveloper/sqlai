package com.sqlai.core.logging;

import java.time.Instant;

public enum LogCategory implements Logger {
    APPLICATION("Application"), PROJECT("Project"), CONNECTION("Connection"), SCHEMA("Schema"),
    SQL("SQL"), TABLE("Table"), FILE("File"), TERMINAL("Terminal"), AGENT("Agent"),
    MODEL("Model"), APPROVAL("Approval"), SEARCH("Web search");

    private final String label;

    LogCategory(String label) {
        this.label = label;
    }

    @Override
    public void log(Level level, String message, String details) {
        LogStore.session().add(new LogEntry(Instant.now(), level, this, message, details));
    }

    @Override
    public String toString() {
        return label;
    }
}
