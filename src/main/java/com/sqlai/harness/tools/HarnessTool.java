package com.sqlai.harness.tools;

import dev.langchain4j.agent.tool.ToolSpecification;

public interface HarnessTool {

    String name();

    ToolSpecification specification();

    boolean isWriteTool();

    default boolean mayOverwriteFile() {
        return false;
    }

    default String prepare(String argumentsJson, ToolExecutionContext context) throws Exception {
        return argumentsJson;
    }

    default String extractSqlPayload(String argumentsJson) {
        return null;
    }

    String execute(String argumentsJson, ToolExecutionContext context) throws Exception;
}
