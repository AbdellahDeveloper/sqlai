package com.sqlai.harness.tools;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import com.fasterxml.jackson.databind.JsonNode;
import com.sqlai.harness.risk.JSqlParserRiskClassifier;
import com.sqlai.harness.risk.RiskAssessment;
import com.sqlai.harness.risk.RiskLevel;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public class ExplainQueryTool implements HarnessTool {

    private final JSqlParserRiskClassifier classifier = new JSqlParserRiskClassifier();

    @Override
    public String name() {
        return "explain_query";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("Run plain EXPLAIN on a SELECT query without executing it.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("sql", "Single SELECT SQL statement to explain")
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
            return "Error: explain_query only accepts a single plain SELECT query.";
        }
        try (Connection conn = context.openDatabaseConnection();
             Statement stmt = conn.createStatement()) {
            context.registerActiveStatement(stmt);
            stmt.setQueryTimeout(context.getStatementTimeoutSeconds());
            try (ResultSet rs = stmt.executeQuery("EXPLAIN " + sql)) {
                return ToolArgs.formatResultSet(rs, context.getRowLimit());
            } finally {
                context.clearActiveStatement();
            }
        }
    }
}
