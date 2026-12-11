package com.sqlai.harness.model;

import java.time.Instant;
import java.util.UUID;

public record MessageRecord(
        String id,
        String conversationId,
        MessageType type,
        String content,
        String toolCallId,
        String toolName,
        String metadataJson,
        Instant createdAt
) {
    public static MessageRecord of(String conversationId, MessageType type, String content) {
        return new MessageRecord(UUID.randomUUID().toString(), conversationId, type, content, null, null, null, Instant.now());
    }

    public static MessageRecord tool(String conversationId, MessageType type, String content, String toolCallId, String toolName, String metadataJson) {
        return new MessageRecord(UUID.randomUUID().toString(), conversationId, type, content, toolCallId, toolName, metadataJson, Instant.now());
    }
}
