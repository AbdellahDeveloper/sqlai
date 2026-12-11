package com.sqlai.harness.tools;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.fasterxml.jackson.databind.JsonNode;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public class WriteProjectFileTool implements HarnessTool {

    @Override
    public String name() {
        return "write_file";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description("Write content to a file inside the current project directory in Act mode.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("path", "Relative path inside the project directory")
                        .addStringProperty("content", "Full file content to write")
                        .required("path", "content")
                        .build())
                .build();
    }

    @Override
    public boolean isWriteTool() {
        return true;
    }

    @Override
    public String execute(String argumentsJson, ToolExecutionContext context) throws Exception {
        JsonNode args = ToolArgs.parse(argumentsJson);
        String relPath = ToolArgs.str(args, "path");
        String content = ToolArgs.str(args, "content");
        Path safePath = context.resolveSafeProjectPath(relPath);
        if (safePath.getParent() != null) {
            Files.createDirectories(safePath.getParent());
        }
        Files.writeString(safePath, content, StandardCharsets.UTF_8);
        return "Wrote " + content.length() + " chars to " + relPath;
    }
}
