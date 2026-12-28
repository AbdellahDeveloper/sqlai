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
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    public static MessageRecord assistant(String id, String text, java.util.List<String> sources) {
        String metadata = sources.isEmpty() ? null : JSON.createObjectNode().putPOJO("sources", sources).toString();
        return tool(id, MessageType.ASSISTANT, text, null, null, metadata);
    }

    public com.fasterxml.jackson.databind.JsonNode metadata() {
        try {
            return metadataJson == null ? JSON.createObjectNode() : JSON.readTree(metadataJson);
        } catch (java.io.IOException e) {
            return JSON.createObjectNode();
        }
    }

    public java.util.List<String> sources() {
        var links = new java.util.ArrayList<String>();
        metadata().path("sources").forEach(link -> links.add(link.asText()));
        return links;
    }

    public static MessageRecord of(String conversationId, MessageType type, String content) {
        return new MessageRecord(UUID.randomUUID().toString(), conversationId, type, content, null, null, null, Instant.now());
    }

    public static MessageRecord tool(String conversationId, MessageType type, String content, String toolCallId, String toolName, String metadataJson) {
        return new MessageRecord(UUID.randomUUID().toString(), conversationId, type, content, toolCallId, toolName, metadataJson, Instant.now());
    }
}
