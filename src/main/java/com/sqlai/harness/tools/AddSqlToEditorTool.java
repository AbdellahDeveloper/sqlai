package com.sqlai.harness.tools;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public class AddSqlToEditorTool implements HarnessTool {

    @Override
    public String name() {
        return "add_sql_to_editor";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("Insert SQL text into the active SQL editor tab in Act mode.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("sql", "SQL text to insert into the editor")
                        .required("sql")
                        .build())
                .build();
    }

    @Override
    public boolean isWriteTool() {
        return true;
    }

    @Override
    public String extractSqlPayload(String argumentsJson) {
        return ToolArgs.str(ToolArgs.parse(argumentsJson), "sql");
    }

    @Override
    public String execute(String argumentsJson, ToolExecutionContext context) {
        EditorBridge bridge = context.getEditorBridge();
        if (bridge == null) {
            return "Error: No active SQL editor available.";
        }
        String sql = extractSqlPayload(argumentsJson);
        if (sql.isBlank()) {
            return "Error: 'sql' parameter is required.";
        }
        bridge.insertSql(sql);
        return "Proposed SQL insertion for file review.";
    }
}
