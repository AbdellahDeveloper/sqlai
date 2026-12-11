package com.sqlai.harness.tools;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import com.sqlai.harness.risk.JSqlParserRiskClassifier;
import com.sqlai.harness.risk.RiskAssessment;
import com.sqlai.harness.risk.RiskLevel;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public class RunSelectTool implements HarnessTool {

    private final JSqlParserRiskClassifier classifier = new JSqlParserRiskClassifier();

    @Override
    public String name() {
        return "run_select";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("Execute a read-only SELECT query with row limit and timeout.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("sql", "Single SELECT SQL statement to run")
                        .required("sql")
                        .build())
                .build();
    }

    @Override
    public boolean isWriteTool() {
        return false;
    }

    @Override
    public String extractSqlPayload(String argumentsJson) {
        return ToolArgs.str(ToolArgs.parse(argumentsJson), "sql");
    }

    @Override
    public String execute(String argumentsJson, ToolExecutionContext context) throws Exception {
        String sql = extractSqlPayload(argumentsJson);
        RiskAssessment risk = classifier.classify(sql);
        if (risk.level() != RiskLevel.NORMAL) {
            return "Error: run_select rejected non-SELECT SQL: " + String.join("; ", risk.reasons());
        }
        try (Connection conn = context.openDatabaseConnection()) {
            conn.setReadOnly(true);
            try (Statement stmt = conn.createStatement()) {
                context.registerActiveStatement(stmt);
                stmt.setMaxRows(context.getRowLimit());
                stmt.setQueryTimeout(context.getStatementTimeoutSeconds());
                try (ResultSet rs = stmt.executeQuery(sql)) {
                    return ToolArgs.formatResultSet(rs, context.getRowLimit());
                } finally {
                    context.clearActiveStatement();
                }
            }
        }
    }
}
