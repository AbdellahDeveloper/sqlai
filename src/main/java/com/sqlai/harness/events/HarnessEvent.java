package com.sqlai.harness.events;

import java.time.Instant;
import java.util.Objects;

import com.sqlai.harness.policy.AgentMode;
import com.sqlai.harness.policy.ApprovalDecision;
import com.sqlai.harness.risk.RiskAssessment;

public sealed interface HarnessEvent permits
        HarnessEvent.RunStarted,
        HarnessEvent.TokenStreamed,
        HarnessEvent.AssistantSegment,
        HarnessEvent.AssistantCompleted,
        HarnessEvent.ToolCallRequested,
        HarnessEvent.ToolCallCompleted,
        HarnessEvent.ApprovalNeeded,
        HarnessEvent.ApprovalResolved,
        HarnessEvent.TokenUsageRecorded,
        HarnessEvent.ContextCompacted,
        HarnessEvent.ModeChanged,
        HarnessEvent.AgentError,
        HarnessEvent.RunFinished {

    Instant timestamp();

    default String conversationId() {
        return null;
    }

    record RunStarted(String conversationId, String prompt, AgentMode mode, Instant timestamp) implements HarnessEvent {
        public RunStarted(String conversationId, String prompt, AgentMode mode) {
            this(conversationId, prompt, mode, Instant.now());
        }
    }

    record TokenStreamed(String conversationId, String token, Instant timestamp) implements HarnessEvent {
        public TokenStreamed(String conversationId, String token) {
            this(conversationId, token, Instant.now());
        }
    }

    record AssistantSegment(String conversationId, String text, Instant timestamp) implements HarnessEvent {
        public AssistantSegment(String conversationId, String text) {
            this(conversationId, text, Instant.now());
        }
    }

    record AssistantCompleted(String conversationId, String fullText, java.util.List<String> sources, Instant timestamp) implements HarnessEvent {
        public AssistantCompleted(String conversationId, String fullText) {
            this(conversationId, fullText, java.util.List.of(), Instant.now());
        }
    }

    record ToolCallRequested(String conversationId, String toolCallId, String toolName, String argumentsJson, Instant timestamp) implements HarnessEvent {
        public ToolCallRequested(String conversationId, String toolCallId, String toolName, String argumentsJson) {
            this(conversationId, toolCallId, toolName, argumentsJson, Instant.now());
        }
    }

    enum ToolStatus {
        DONE, FAILED, REJECTED, CANCELLED
    }

    record ToolCallCompleted(String conversationId, String toolCallId, String toolName, String result,
                             ToolStatus status, long durationMs, Instant timestamp) implements HarnessEvent {
        public ToolCallCompleted(String conversationId, String toolCallId, String toolName, String result, ToolStatus status, long durationMs) {
            this(conversationId, toolCallId, toolName, result, status, durationMs, Instant.now());
        }
    }

    record ApprovalNeeded(String conversationId, String approvalId, String toolName, String payload, RiskAssessment risk, Instant timestamp) implements HarnessEvent {
        public ApprovalNeeded(String conversationId, String approvalId, String toolName, String payload, RiskAssessment risk) {
            this(conversationId, approvalId, toolName, payload, risk, Instant.now());
        }
    }

    record ApprovalResolved(String conversationId, String approvalId, ApprovalDecision decision, String reason, Instant timestamp) implements HarnessEvent {
        public ApprovalResolved(String conversationId, String approvalId, ApprovalDecision decision, String reason) {
            this(conversationId, approvalId, decision, reason, Instant.now());
        }
    }

    record TokenUsageRecorded(String conversationId, int inputTokens, int outputTokens, int totalTokens, Instant timestamp) implements HarnessEvent {
        public TokenUsageRecorded(String conversationId, int inputTokens, int outputTokens, int totalTokens) {
            this(conversationId, inputTokens, outputTokens, totalTokens, Instant.now());
        }
    }

    record ContextCompacted(String conversationId, int originalMessageCount, int compactedMessageCount, Instant timestamp) implements HarnessEvent {
        public ContextCompacted(String conversationId, int originalMessageCount, int compactedMessageCount) {
            this(conversationId, originalMessageCount, compactedMessageCount, Instant.now());
        }
    }

    record ModeChanged(AgentMode previousMode, AgentMode newMode, Instant timestamp) implements HarnessEvent {
        public ModeChanged(AgentMode previousMode, AgentMode newMode) {
            this(previousMode, newMode, Instant.now());
        }
    }

    record AgentError(String conversationId, String message, Throwable cause, Instant timestamp) implements HarnessEvent {
        public AgentError(String conversationId, String message, Throwable cause) {
            this(conversationId, Objects.requireNonNullElse(message, "Unknown error"), cause, Instant.now());
        }
    }

    record RunFinished(String conversationId, boolean cancelled, int stepsExecuted, Instant timestamp) implements HarnessEvent {
        public RunFinished(String conversationId, boolean cancelled, int stepsExecuted) {
            this(conversationId, cancelled, stepsExecuted, Instant.now());
        }
    }
}
