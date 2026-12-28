package com.sqlai.harness.tools;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public final class ListSqlFilesTool implements HarnessTool {
    public String name() {
        return "list_sql_files";
    }

    public boolean isWriteTool() {
        return false;
    }

    public ToolSpecification specification() {
        return ToolSpecification.builder().name(name()).description("List SQL scripts recursively, returning paths relative to SQL Scripts.")
                .parameters(JsonObjectSchema.builder().addStringProperty("folder", "Optional relative folder under SQL Scripts").build())
                .build();
    }

    public String execute(String argumentsJson, ToolExecutionContext context) throws Exception {
        String folder = ToolArgs.str(ToolArgs.parse(argumentsJson), "folder");
        return context.scripts().list(folder, context.review() == null ? java.util.List.of() : context.review().changes());
    }
}
