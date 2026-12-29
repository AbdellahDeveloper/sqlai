package com.sqlai.harness.tools;

import java.sql.Connection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.MetadataRepository;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public class SearchSchemaTool implements HarnessTool {

    @Override
    public String name() {
        return "search_schema";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("Search table and column names matching a keyword.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("keyword", "Case-insensitive keyword to match against table or column names")
                        .required("keyword")
                        .build())
                .build();
    }

    @Override
    public boolean isWriteTool() {
        return false;
    }

    @Override
    public String execute(String argumentsJson, ToolExecutionContext context) throws Exception {
        JsonNode args = ToolArgs.parse(argumentsJson);
        String keyword = ToolArgs.str(args, "keyword").toLowerCase(Locale.ROOT);
        if (keyword.isBlank()) {
            return "Error: 'keyword' parameter is required.";
        }
        try (Connection conn = context.openDatabaseConnection()) {
            DatabaseProvider provider = context.getDatabaseProvider();
            MetadataRepository repo = provider.createMetadataRepository(conn);
            Map<String, List<String>> schema = repo.getCompletionSchema();
            StringBuilder sb = new StringBuilder();
            int matches = 0;
            for (Map.Entry<String, List<String>> entry : schema.entrySet()) {
                String table = entry.getKey();
                boolean tableMatches = table.toLowerCase(Locale.ROOT).contains(keyword);
                List<String> matchedCols = entry.getValue().stream()
                        .filter(col -> col.toLowerCase(Locale.ROOT).contains(keyword))
                        .toList();
                if (tableMatches || !matchedCols.isEmpty()) {
                    sb.append(table);
                    if (!matchedCols.isEmpty()) {
                        sb.append(": ").append(String.join(", ", matchedCols));
                    }
                    sb.append('\n');
                    matches++;
                    if (matches >= 50) {
                        sb.append("[truncated]");
                        break;
                    }
                }
            }
            return matches == 0 ? "No matching tables or columns for: " + keyword : sb.toString();
        }
    }
}
