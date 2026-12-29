package com.sqlai.harness.tools;

import com.fasterxml.jackson.databind.JsonNode;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public class WriteProjectFileTool implements HarnessTool {

    private final boolean createOnly;

    public WriteProjectFileTool() {
        this(false);
    }

    WriteProjectFileTool(boolean createOnly) {
        this.createOnly = createOnly;
    }

    @Override
    public String name() {
        return createOnly ? "create_sql_file" : "write_file";
    }

    @Override
    public ToolSpecification specification() {
        return ToolSpecification.builder()
                .name(name())
                .description(createOnly ? "Create a new file under SQL Scripts without overwriting an existing file."
                        : "Save or replace a file under SQL Scripts in Act mode.")
                .parameters(JsonObjectSchema.builder()
                        .addStringProperty("path", SqlScripts.PATH_HINT)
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
    public boolean mayOverwriteFile() {
        return !createOnly;
    }

    @Override
    public String execute(String argumentsJson, ToolExecutionContext context) throws Exception {
        JsonNode args = ToolArgs.parse(argumentsJson);
        if (!args.path("content").isTextual()) {
            return "Error: SQL file content is required";
        }
        return write(args, context, ignored -> ToolArgs.str(args, "content"));
    }

    protected String write(JsonNode args, ToolExecutionContext context, java.util.function.UnaryOperator<String> edit)
            throws java.io.IOException {
        String relPath = ToolArgs.str(args, "path");
        if (context.review() != null) {
            return context.review().stage(relPath, edit, createOnly);
        }
        var review = new ScriptReview(context.getProjectRoot(), () -> {});
        String result = review.stage(relPath, edit, createOnly);
        var change = review.find(context.resolveSafeProjectPath(relPath));
        if (change == null) {
            return result;
        }
        review.resolve(change, true);
        return "Wrote " + change.proposed().length() + " chars to " + relPath;
    }
}
