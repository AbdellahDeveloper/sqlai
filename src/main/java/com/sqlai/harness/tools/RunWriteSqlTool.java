package com.sqlai.harness.tools;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public class RunWriteSqlTool implements HarnessTool {

    @Override
    public String name() {
        return "run_write_sql";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("Execute a modifying SQL statement (INSERT, UPDATE, DELETE, or DDL) in Act mode.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("sql", "SQL statement to execute")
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
    public String execute(String argumentsJson, ToolExecutionContext context) throws Exception {
        String sql = extractSqlPayload(argumentsJson);
        if (sql.isBlank()) {
            return "Error: 'sql' parameter is required.";
        }
        return SqlExecution.write(context, sql, false);
    }
}
