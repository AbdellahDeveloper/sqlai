package com.sqlai.harness.llm;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ReasoningEffort;

public final class AntigravityCliStreamingChatModel extends CliStreamingModel {
    public AntigravityCliStreamingChatModel(ModelConfig config) {
        super(config);
    }

    @Override
    public List<String> buildCommand() {
        var command = new java.util.ArrayList<>(List.of(executable("agy"), "--input-format", "stream-json",
                "--output-format", "stream-json", "--model", config.getModelId().replaceFirst("^antigravity/", ""),
                "--disable-slash-commands", "--sandbox"));
        if (config.getReasoningEffort() != ReasoningEffort.DEFAULT) {
            command.addAll(List.of("--effort", config.getReasoningEffort().getCliValue()));
        }
        return List.copyOf(command);
    }

    @Override
    protected void prepare(ProcessBuilder builder) throws java.io.IOException {
        var settings = builder.directory().toPath().resolve("permissions.json");
        var deny = List.of("command(*)", "mcp(*)", "read_file(*)", "write_file(*)", "read_url(*)",
                "execute_url(*)", "download_url(*)");
        CliStreamingChatModelSupport.MAPPER.writeValue(settings.toFile(),
                java.util.Map.of("permissions", java.util.Map.of("deny", deny)));
        settings.toFile().deleteOnExit();
        builder.command().addAll(List.of("--settings", settings.toString()));
    }

    @Override
    protected String input(String prompt) throws Exception {
        return CliStreamingChatModelSupport.MAPPER.writeValueAsString(java.util.Map.of("event", "user",
                "message", java.util.Map.of("content", prompt))) + "\n";
    }

    @Override
    protected void accept(JsonNode event, Output output) {
        var step = event.path("step_update");
        if ("agent_response".equals(step.path("step_type").asText())) {
            output.append(step.path("text_delta").asText(""));
        }
        output.usage(step.path("usage"));
        var result = event.path("result");
        if ("ERROR".equalsIgnoreCase(result.path("status").asText()) || event.hasNonNull("error")) {
            throw new IllegalStateException("Antigravity request failed. Check model, sandbox and CLI login.");
        }
        output.usage(result.path("usage"));
        output.fallback(result.path("response").asText(""));
    }
}
