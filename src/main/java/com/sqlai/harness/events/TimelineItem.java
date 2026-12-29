package com.sqlai.harness.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sqlai.harness.model.MessageRecord;
import com.sqlai.harness.model.MessageType;

import java.util.List;

public sealed interface TimelineItem {
    ObjectMapper JSON = new ObjectMapper();

    record User(String text, String mode) implements TimelineItem {}
    record Assistant(String text, List<String> sources, boolean intermediate) implements TimelineItem {}
    record Call(String id, String name, String arguments) implements TimelineItem {}
    record Result(String id, String name, String output, HarnessEvent.ToolStatus status, long duration) implements TimelineItem {}
    record Error(String message) implements TimelineItem {}
    record Finished(boolean cancelled, int steps) implements TimelineItem {}

    static TimelineItem from(HarnessEvent event) {
        return switch (event) {
            case HarnessEvent.AssistantSegment e -> new Assistant(e.text(), List.of(), true);
            case HarnessEvent.AssistantCompleted e -> new Assistant(e.fullText(), e.sources(), false);
            case HarnessEvent.ToolCallRequested e -> new Call(e.toolCallId(), e.toolName(), e.argumentsJson());
            case HarnessEvent.ToolCallCompleted e -> new Result(e.toolCallId(), e.toolName(),
                    e.status() == HarnessEvent.ToolStatus.REJECTED ? "" : e.result(), e.status(), e.durationMs());
            case HarnessEvent.AgentError e -> new Error(e.message());
            case HarnessEvent.RunFinished e -> new Finished(e.cancelled(), e.stepsExecuted());
            default -> null;
        };
    }

    default MessageRecord save(String chat) {
        return switch (this) {
            case User u -> MessageRecord.tool(chat, MessageType.USER, u.text(), null, null,
                    JSON.createObjectNode().put("mode", u.mode()).toString());
            case Assistant a -> a.intermediate() ? MessageRecord.of(chat, MessageType.ASSISTANT_SEGMENT, a.text())
                    : MessageRecord.assistant(chat, a.text(), a.sources());
            case Call c -> MessageRecord.tool(chat, MessageType.TOOL_USE, c.arguments(), c.id(), c.name(), null);
            case Result r -> MessageRecord.tool(chat, MessageType.TOOL_RESULT, r.output(), r.id(), r.name(),
                    JSON.createObjectNode().put("status", r.status().name()).put("duration", r.duration()).toString());
            case Error e -> MessageRecord.of(chat, MessageType.ERROR, e.message());
            case Finished f -> MessageRecord.tool(chat, MessageType.RUN_FINISHED, "", null, null,
                    JSON.createObjectNode().put("cancelled", f.cancelled()).put("steps", f.steps()).toString());
        };
    }

    static TimelineItem from(MessageRecord row) {
        var data = row.metadata();
        return switch (row.type()) {
            case USER -> new User(row.content(), data.path("mode").asText(""));
            case ASSISTANT, ASSISTANT_SEGMENT -> new Assistant(row.content(), row.sources(), row.type() == MessageType.ASSISTANT_SEGMENT);
            case TOOL_USE -> new Call(row.toolCallId(), row.toolName(), row.content());
            case TOOL_RESULT -> new Result(row.toolCallId(), row.toolName(), row.content(),
                    HarnessEvent.ToolStatus.valueOf(data.path("status").asText("DONE")), data.path("duration").asLong());
            case ERROR -> new Error(row.content());
            case RUN_FINISHED -> new Finished(data.path("cancelled").asBoolean(), data.path("steps").asInt());
            default -> null;
        };
    }
}
