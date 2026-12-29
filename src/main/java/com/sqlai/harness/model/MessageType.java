package com.sqlai.harness.model;

public enum MessageType {
    SYSTEM,
    USER,
    ASSISTANT,
    TOOL_USE,
    TOOL_RESULT,
    ASSISTANT_SEGMENT,
    ERROR,
    RUN_FINISHED,
    SUMMARY
}
