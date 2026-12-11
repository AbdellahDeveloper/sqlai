package com.sqlai.harness.tools;

import java.sql.Connection;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.MetadataRepository;
import com.sqlai.core.db.model.Column;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public class DescribeTableTool implements HarnessTool {

    @Override
    public String name() {
        return "describe_table";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("Describe columns, types, and nullability for a specific table.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("table", "Exact table name to inspect")
                        .required("table")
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
        String table = ToolArgs.str(args, "table");
        if (table.isBlank()) {
            return "Error: 'table' parameter is required.";
        }
        try (Connection conn = context.openDatabaseConnection()) {
            DatabaseProvider provider = context.getDatabaseProvider();
            MetadataRepository repo = provider.createMetadataRepository(conn);
            String db = context.getConnectionConfig().getDatabase();
            List<Column> columns = repo.listColumns(db, null, table);
            if (columns.isEmpty()) {
                return "No columns found for table: " + table;
            }
            StringBuilder sb = new StringBuilder("column\ttype\tnullable\n");
            for (Column c : columns) {
                sb.append(c.name()).append('\t')
                        .append(c.typeName()).append('\t')
                        .append(c.nullable() ? "YES" : "NO")
                        .append('\n');
            }
            return sb.toString();
        }
    }
}
