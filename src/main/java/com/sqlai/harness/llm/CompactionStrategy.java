package com.sqlai.harness.llm;

import java.util.List;

import dev.langchain4j.data.message.ChatMessage;

public interface CompactionStrategy {

    List<ChatMessage> compact(List<ChatMessage> messages, int currentTokens, int contextWindow);
}
