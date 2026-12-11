package com.sqlai.harness.tools;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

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
        try (Connection conn = context.openDatabaseConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (Statement stmt = conn.createStatement()) {
                context.registerActiveStatement(stmt);
                stmt.setQueryTimeout(context.getStatementTimeoutSeconds());
                boolean hasResultSet = stmt.execute(sql);
                int affected = hasResultSet ? 0 : stmt.getUpdateCount();
                conn.commit();
                return "Executed successfully. Rows affected: " + affected;
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                }
                throw e;
            } finally {
                context.clearActiveStatement();
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        }
    }
}
