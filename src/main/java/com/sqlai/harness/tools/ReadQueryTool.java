package com.sqlai.harness.tools;

import com.sqlai.harness.risk.JSqlParserRiskClassifier;
import com.sqlai.harness.risk.RiskAssessment;
import com.sqlai.harness.risk.RiskLevel;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

abstract class ReadQueryTool implements HarnessTool {
    private final com.sqlai.harness.risk.RiskClassifier classifier = new JSqlParserRiskClassifier();
    private final String name;
    private final String description;
    private final boolean explain;

    ReadQueryTool(String name, String description, boolean explain) {
        this.name = name;
        this.description = description;
        this.explain = explain;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description(description)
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
            return "Error: " + name + " rejected SQL: " + String.join("; ", risk.reasons());
        }
        return SqlExecution.read(context, sql, explain);
    }
}
