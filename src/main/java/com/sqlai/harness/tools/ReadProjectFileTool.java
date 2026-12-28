package com.sqlai.harness.tools;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.fasterxml.jackson.databind.JsonNode;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public class ReadProjectFileTool implements HarnessTool {

    @Override
    public String name() {
        return "read_file";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("Read a SQL file under SQL Scripts.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("path", SqlScripts.PATH_HINT)
                        .required("path")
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
        String relPath = ToolArgs.str(args, "path");
        Path safePath = context.resolveSafeProjectPath(relPath);
        var pending = context.pending(safePath);
        if (pending != null) {
            if (pending.proposed().getBytes(StandardCharsets.UTF_8).length > 32000) {
                throw new java.io.IOException("Select a SQL file of at most 32 KB");
            }
            return pending.proposed();
        }
        if (!Files.exists(safePath) || Files.isDirectory(safePath)) {
            return "Error: File not found: " + relPath;
        }
        return readSql(safePath);
    }

    static String readSql(Path path) throws java.io.IOException {
        if (!Files.isRegularFile(path) || Files.size(path) > 32000) {
            throw new java.io.IOException("Select a SQL file of at most 32 KB");
        }
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
