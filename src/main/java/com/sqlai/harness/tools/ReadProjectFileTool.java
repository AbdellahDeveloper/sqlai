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
                .description("Read a file inside the current project directory.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("path", "Relative path inside the project directory")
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
        if (!Files.exists(safePath) || Files.isDirectory(safePath)) {
            return "Error: File not found: " + relPath;
        }
        return Files.readString(safePath, StandardCharsets.UTF_8);
    }
}
