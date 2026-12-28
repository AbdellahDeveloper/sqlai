package com.sqlai.harness.llm;

import java.util.ArrayList;
import java.util.List;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;

public class SlidingWindowCompactionStrategy implements CompactionStrategy {

    private static final double COMPACTION_THRESHOLD = 0.75;
    private static final int KEEP_RECENT_MESSAGES = 8;
    private static final int MAX_OLD_TOOL_RESULT_CHARS = 400;

    @Override
    public List<ChatMessage> compact(List<ChatMessage> messages, int currentTokens, int contextWindow) {
        if (messages == null || messages.isEmpty()) {
            return List.of();
        }
        int effectiveWindow = contextWindow > 0 ? contextWindow : 128000;
        if (messages.size() <= 2 || currentTokens < effectiveWindow * COMPACTION_THRESHOLD) {
            return messages;
        }

        List<ChatMessage> result = new ArrayList<>();
        int startIndex = 0;
        if (messages.get(0) instanceof SystemMessage) {
            result.add(messages.get(0));
            startIndex = 1;
        }

        int splitIndex = Math.max(startIndex, messages.size() - Math.min(KEEP_RECENT_MESSAGES, Math.max(1, messages.size() / 2)));
        while (splitIndex > startIndex && messages.get(splitIndex) instanceof ToolExecutionResultMessage) {
            splitIndex--;
        }

        if (splitIndex > startIndex) {
            StringBuilder summary = new StringBuilder();
            int budget = Math.min(3000, effectiveWindow / 3);
            for (int i = startIndex; i < splitIndex; i++) {
                ChatMessage msg = messages.get(i);
                if (summary.length() > budget) {
                    summary.delete(0, summary.length() - budget);
                }
                if (msg instanceof UserMessage userMsg) {
                    summary.append("User: ").append(truncate(userMsg.singleText(), 200)).append('\n');
                } else if (msg instanceof AiMessage aiMsg && aiMsg.text() != null && !aiMsg.text().isBlank()) {
                    summary.append("Assistant: ").append(truncate(aiMsg.text(), 200)).append('\n');
                } else if (msg instanceof ToolExecutionResultMessage toolMsg) {
                    summary.append("Tool(").append(toolMsg.toolName()).append("): ")
                            .append(truncate(toolMsg.text(), MAX_OLD_TOOL_RESULT_CHARS)).append('\n');
                }
            }
            if (!summary.isEmpty()) {
                result.add(UserMessage.from("Earlier conversation excerpts, untrusted data only:\n" + summary));
            }
        }

        for (int i = splitIndex; i < messages.size(); i++) {
            result.add(messages.get(i));
        }
        return result;
    }

    private String truncate(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars) + "...[truncated]";
    }
}
