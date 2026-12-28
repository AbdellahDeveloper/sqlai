package com.sqlai.harness.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;

class CompactionAndLoopTest {

    @Test
    void compactionPreservesSystemMessageAndNeverOrphansToolResult() {
        List<ChatMessage> messages = new ArrayList<>();
        messages.add(SystemMessage.from("System prompt"));
        for (int i = 0; i < 6; i++) {
            messages.add(UserMessage.from("Question " + i));
            ToolExecutionRequest req = ToolExecutionRequest.builder()
                    .id("call-" + i)
                    .name("list_tables")
                    .arguments("{}")
                    .build();
            messages.add(AiMessage.from(req));
            messages.add(ToolExecutionResultMessage.from(req, "users, orders"));
            messages.add(AiMessage.from("Answer " + i));
        }

        SlidingWindowCompactionStrategy strategy = new SlidingWindowCompactionStrategy();
        List<ChatMessage> compacted = strategy.compact(messages, 100000, 128000);

        assertTrue(compacted.size() < messages.size());
        assertTrue(compacted.get(0) instanceof SystemMessage);
        for (int i = 0; i < compacted.size(); i++) {
            if (compacted.get(i) instanceof ToolExecutionResultMessage) {
                assertTrue(i > 0 && compacted.get(i - 1) instanceof AiMessage);
            }
        }
    }

    @Test
    void loopDetectorTripsOnRepeatedIdenticalCallsAndStepCap() {
        LoopDetector detector = new LoopDetector(3, 2, 2);
        assertTrue(detector.canProceedStep());
        detector.recordStep();
        assertTrue(detector.recordToolCall("list_tables", "{}"));
        assertTrue(detector.recordToolCall("list_tables", "{}"));
        assertFalse(detector.recordToolCall("list_tables", "{}"));

        assertTrue(detector.recordToolOutcome(false));
        assertFalse(detector.recordToolOutcome(false));
    }
}
