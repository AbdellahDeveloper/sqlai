package com.sqlai.harness.agents;

import java.util.List;
import java.util.Objects;

import com.sqlai.harness.model.HarnessConfig;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.policy.AgentMode;
import com.sqlai.harness.tools.ToolExecutionContext;

import dev.langchain4j.data.message.ChatMessage;

public record AgentRunRequest(
        String conversationId,
        String prompt,
        AgentMode mode,
        ModelConfig modelConfig,
        HarnessConfig harnessConfig,
        List<ChatMessage> history,
        ToolExecutionContext context,
        ApprovalHandler approvalHandler
) {
    public AgentRunRequest {
        Objects.requireNonNull(conversationId, "Conversation ID cannot be null");
        Objects.requireNonNull(prompt, "Prompt cannot be null");
        mode = mode != null ? mode : AgentMode.PLAN;
        history = history != null ? List.copyOf(history) : List.of();
    }
}
