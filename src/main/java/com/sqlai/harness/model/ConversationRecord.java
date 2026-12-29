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
    public boolean matchesSearch(String query) {
        return query == null || query.isBlank()
                || title.toLowerCase(java.util.Locale.ROOT).contains(query.strip().toLowerCase(java.util.Locale.ROOT));
    }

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
