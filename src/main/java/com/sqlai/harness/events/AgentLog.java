package com.sqlai.harness.events;

import static com.sqlai.core.logging.LogCategory.AGENT;
import static com.sqlai.core.logging.LogCategory.APPROVAL;
import static com.sqlai.core.logging.LogCategory.FILE;
import static com.sqlai.core.logging.LogCategory.SEARCH;
import static com.sqlai.core.logging.LogCategory.SQL;
import static com.sqlai.core.logging.LogCategory.SCHEMA;

import com.sqlai.core.logging.LogCategory;
import com.sqlai.core.logging.Logger;
import com.sqlai.harness.policy.ApprovalDecision;
import java.util.Map;

final class AgentLog {
    private record Action(LogCategory category, String label, String key) {}

    private static final Map<String, Action> ACTIONS = java.util.stream.Stream.of(
            new Action(SQL, "Read query", "run_select"),
            new Action(SQL, "SQL change", "run_write_sql"),
            new Action(SQL, "Query plan", "explain_query"),
            new Action(SQL, "Script execution", "run_sql_file"),
            new Action(SCHEMA, "Table listing", "list_tables"),
            new Action(SCHEMA, "Schema search", "search_schema"),
            new Action(SCHEMA, "Table inspection", "describe_table"),
            new Action(FILE, "Script read", "read_file"),
            new Action(FILE, "Script update", "update_file"),
            new Action(FILE, "Script creation", "create_sql_file"),
            new Action(FILE, "Script replacement", "write_file"),
            new Action(FILE, "Script listing", "list_sql_files"),
            new Action(FILE, "Editor insertion", "add_sql_to_editor"),
            new Action(FILE, "Editor inspection", "get_editor_state"),
            new Action(SEARCH, "Web search", "web_search"))
            .collect(java.util.stream.Collectors.toUnmodifiableMap(Action::key, action -> action));
    private static final Action UNKNOWN = new Action(AGENT, "Tool call", "Unrecognized tool");

    private AgentLog() {}

    private static Action action(String name) {
        return name == null ? UNKNOWN : ACTIONS.getOrDefault(name, UNKNOWN);
    }

    static void record(HarnessEvent event) {
        switch (event) {
            case HarnessEvent.RunStarted start -> AGENT.info("Assistant started", start.mode() + " mode");
            case HarnessEvent.ToolCallCompleted tool -> {
                var action = action(tool.toolName());
                String details = "Assistant - " + action.key() + " - " + tool.durationMs() + " ms";
                switch (tool.status()) {
                    case DONE -> action.category().success(action.label() + " completed", details);
                    case REJECTED -> action.category().warning(action.label() + " rejected", details);
                    case CANCELLED -> action.category().warning(action.label() + " cancelled", details);
                    case FAILED -> action.category().log(Logger.Level.ERROR, action.label() + " failed", details + " - See conversation");
                }
            }
            case HarnessEvent.ApprovalNeeded request -> APPROVAL.info("Approval requested",
                    action(request.toolName()).label() + (request.risk() == null ? "" : " - " + request.risk().level()));
            case HarnessEvent.ApprovalResolved result -> {
                if (result.decision() == null || result.decision() == ApprovalDecision.REJECT) {
                    APPROVAL.warning("Action rejected");
                } else {
                    APPROVAL.success("Action approved", result.decision().name());
                }
            }
            case HarnessEvent.ContextCompacted compact -> AGENT.info("Conversation context compacted",
                    compact.originalMessageCount() + " messages reduced to " + compact.compactedMessageCount());
            case HarnessEvent.RunFinished end -> AGENT.info(end.cancelled() ? "Assistant cancelled" : "Assistant run ended",
                    "Steps completed - " + end.stepsExecuted());
            case HarnessEvent.AgentError error -> AGENT.error(error.cause() == null ? "Assistant reached a run limit" : "Assistant request failed", error.cause());
            default -> { }
        }
    }
}
