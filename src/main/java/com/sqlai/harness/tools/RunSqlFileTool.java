package com.sqlai.harness.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public final class RunSqlFileTool implements HarnessTool {
    private static final ObjectMapper JSON = new ObjectMapper();

    public String name() {
        return "run_sql_file";
    }

    public boolean isWriteTool() {
        return true;
    }

    public ToolSpecification specification() {
        return ToolSpecification.builder().name(name())
                .description("Execute a reviewed SQL file in Act mode")
                .parameters(JsonObjectSchema.builder().addStringProperty("path", SqlScripts.PATH_HINT).required("path").build())
                .build();
    }

    @Override
    public String prepare(String args, ToolExecutionContext context) throws Exception {
        String path = ToolArgs.str(ToolArgs.parse(args), "path");
        var file = context.resolveSafeProjectPath(path);
        if (context.pending(file) != null) {
            throw new IllegalStateException("Accept the pending changes before running this file.");
        }
        String sql = ReadProjectFileTool.readSql(file);
        return JSON.createObjectNode().put("sql", sql).toString();
    }

    @Override
    public String extractSqlPayload(String args) {
        return ToolArgs.str(ToolArgs.parse(args), "sql");
    }

    public String execute(String args, ToolExecutionContext context) throws Exception {
        return SqlExecution.write(context, extractSqlPayload(args), true);
    }
}
