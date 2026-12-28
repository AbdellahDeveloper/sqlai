package com.sqlai.harness.model;

import java.time.Instant;
import java.util.UUID;

public record ConversationRecord(
        String conversationId,
        String title,
        String mode,
        String modelId,
        String harnessId,
        Instant createdAt
) {
    @Override
    public String toString() {
        return title;
    }

    public static ConversationRecord create(String title, String mode, String modelId, String harnessId) {
        return new ConversationRecord(
                UUID.randomUUID().toString(),
                title != null && !title.isBlank() ? title : "New Chat",
                mode != null ? mode : "PLAN",
                modelId,
                harnessId,
                Instant.now()
        );
    }
}
