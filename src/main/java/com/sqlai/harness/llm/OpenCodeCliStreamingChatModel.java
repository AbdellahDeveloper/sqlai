package com.sqlai.harness.llm;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ReasoningEffort;

public final class OpenCodeCliStreamingChatModel extends CliStreamingModel {
    public OpenCodeCliStreamingChatModel(ModelConfig config) {
        super(config);
    }

    @Override
    public List<String> buildCommand() {
        String model = config.getModelId();
        if (config.getReasoningEffort() != ReasoningEffort.DEFAULT) {
            model = model.split("#", 2)[0] + "#" + config.getReasoningEffort().getCliValue();
        }
        return List.of(executable("opencode"), "run", "--standalone", "--format", "json", "--model", model);
    }

    @Override
    protected void prepare(ProcessBuilder builder) {
        builder.environment().put("OPENCODE_CONFIG_CONTENT", "{\"permission\":{\"*\":\"deny\"}}");
    }

    @Override
    protected void accept(JsonNode event, Output output) {
        var part = event.path("part");
        switch (event.path("type").asText()) {
            case "text" -> output.append(part.path("text").asText(event.path("text").asText("")));
            case "step_finish" -> output.usage(part.path("tokens"));
            case "error" -> {
                var error = event.path("error");
                if (error.path("status").asInt() == 429 || error.path("type").asText().equals("provider.free-limit")) {
                    throw new IllegalStateException("OpenCode usage limit reached. Choose another model or try later.");
                }
                throw new IllegalStateException("OpenCode request failed. Check the model and CLI login.");
            }
            case "tool_use" -> throw new IllegalStateException("Unexpected native OpenCode tool request");
        }
    }
}
