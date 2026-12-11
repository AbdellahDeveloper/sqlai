package com.sqlai.harness.tools;

import java.sql.Connection;
import java.util.List;

import com.sqlai.core.db.DatabaseProvider;
import com.sqlai.core.db.MetadataRepository;
import com.sqlai.core.db.model.Table;

import dev.langchain4j.agent.tool.ToolSpecification;

public class ListTablesTool implements HarnessTool {

    @Override
    public String name() {
        return "list_tables";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("List all tables in the active database. Use before writing queries to verify exact table names.")
                .build();
    }

    @Override
    public boolean isWriteTool() {
        return false;
    }

    @Override
    public String execute(String argumentsJson, ToolExecutionContext context) throws Exception {
        try (Connection conn = context.openDatabaseConnection()) {
            DatabaseProvider provider = context.getDatabaseProvider();
            MetadataRepository repo = provider.createMetadataRepository(conn);
            String db = context.getConnectionConfig().getDatabase();
            List<Table> tables = repo.listTables(db, null);
            if (tables.isEmpty()) {
                return "No tables found.";
            }
            StringBuilder sb = new StringBuilder();
            for (Table t : tables) {
                sb.append(t.name()).append('\n');
            }
            return sb.toString();
        }
    }
}
