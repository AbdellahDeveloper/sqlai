package com.sqlai.harness.tools;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public final class UpdateProjectFileTool extends WriteProjectFileTool {
    @Override
    public String name() {
        return "update_file";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder().name(name())
                .description("Replace one unique literal block in an existing SQL script or pending proposal. Read the file first.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("path", SqlScripts.PATH_HINT)
                        .addStringProperty("old_text", "Exact nonempty text to replace. Include enough context for a unique match.")
                        .addStringProperty("new_text", "Replacement text, or an empty string to remove the block.")
                        .required("path", "old_text", "new_text").build())
                .build();
    }

    @Override
    public String execute(String argumentsJson, ToolExecutionContext context) throws java.io.IOException {
        var args = ToolArgs.parse(argumentsJson);
        if (!args.path("old_text").isTextual() || !args.path("new_text").isTextual() || args.path("old_text").asText().isEmpty()) {
            return "Error: Provide nonempty old_text and a string new_text.";
        }
        String before = args.get("old_text").asText();
        String after = args.get("new_text").asText();
        try {
            return write(args, context, text -> replace(text, before, after));
        } catch (IllegalArgumentException e) {
            return "Error: " + e.getMessage();
        }
    }

    private static String replace(String text, String before, String after) {
        if (text == null) {
            throw new IllegalArgumentException("File not found. Use create_sql_file for new scripts.");
        }
        String newline = text.contains("\r\n") ? "\r\n" : "\n";
        before = before.replace("\r\n", "\n").replace("\n", newline);
        after = after.replace("\r\n", "\n").replace("\n", newline);
        int index = text.indexOf(before);
        if (index < 0) {
            throw new IllegalArgumentException("No matching text. Read the latest file and retry.");
        }
        if (index != text.lastIndexOf(before)) {
            throw new IllegalArgumentException("Multiple matches. Include more surrounding text.");
        }
        return text.substring(0, index) + after + text.substring(index + before.length());
    }
}
