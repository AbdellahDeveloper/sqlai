package com.sqlai.harness.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonNumberSchema;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;

final class CliStreamingChatModelSupport {

    static final ObjectMapper MAPPER = new ObjectMapper();

    private CliStreamingChatModelSupport() {
    }

    static String formatPrompt(ChatRequest chatRequest) {
        StringBuilder sb = new StringBuilder();
        for (ChatMessage msg : chatRequest.messages()) {
            switch (msg) {
                case SystemMessage sys -> sb.append("[SYSTEM]\n").append(sys.text()).append("\n\n");
                case UserMessage usr -> sb.append("[USER]\n").append(usr.singleText()).append("\n\n");
                case AiMessage ai -> {
                    sb.append("[ASSISTANT]\n");
                    if (ai.text() != null && !ai.text().isBlank()) {
                        sb.append(ai.text()).append("\n");
                    }
                    if (ai.hasToolExecutionRequests()) {
                        for (ToolExecutionRequest req : ai.toolExecutionRequests()) {
                            sb.append("ToolCall(").append(req.name()).append(", ").append(req.arguments()).append(")\n");
                        }
                    }
                    sb.append("\n");
                }
                case ToolExecutionResultMessage toolRes ->
                        sb.append("[TOOL_RESULT name=").append(toolRes.toolName()).append("]\n")
                                .append(toolRes.text()).append("\n\n");
                default -> sb.append("[MESSAGE]\n").append(msg.toString()).append("\n\n");
            }
        }

        List<ToolSpecification> tools = chatRequest.toolSpecifications();
        if (tools != null && !tools.isEmpty()) {
            sb.append("[SQLAI_TOOLS]\n");
            sb.append("Do not invoke any built-in CLI tools or filesystem/shell tools of your own.\n");
            sb.append("You may ONLY use the SQLAI tools listed below.\n");
            sb.append("To invoke one or more SQLAI tools, respond ONLY with a JSON object in this exact format:\n");
            sb.append("{\"tool_calls\":[{\"name\":\"tool_name\",\"arguments\":{...}}]}\n");
            sb.append("If no tool is needed, respond normally with plain text or markdown.\n\n");
            for (ToolSpecification spec : tools) {
                sb.append("- ").append(spec.name());
                if (spec.description() != null && !spec.description().isBlank()) {
                    sb.append(": ").append(spec.description());
                }
                sb.append(" | parameters: ").append(serializeSchema(spec.parameters())).append("\n");
            }
            sb.append("\n");
        } else {
            sb.append("[INSTRUCTION]\n");
            sb.append("Do not invoke any built-in CLI tools. Respond directly with text.\n\n");
        }

        return sb.toString().trim();
    }

    static AiMessage parseAssistantMessage(String rawText) {
        String text = rawText != null ? rawText.trim() : "";
        String candidate = extractJsonObject(text);
        if (candidate != null) {
            try {
                JsonNode root = MAPPER.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(candidate);
                JsonNode callsNode = root.get("tool_calls");
                if (callsNode != null && callsNode.isArray() && !callsNode.isEmpty()) {
                    List<ToolExecutionRequest> requests = new ArrayList<>();
                    for (JsonNode call : callsNode) {
                        String name = call.path("name").asText("");
                        if (name.isBlank() || !call.path("arguments").isObject()) {
                            throw new IllegalArgumentException("Invalid tool request");
                        }
                        String argsJson = MAPPER.writeValueAsString(call.get("arguments"));
                        requests.add(ToolExecutionRequest.builder()
                                .id(UUID.randomUUID().toString())
                                .name(name)
                                .arguments(argsJson)
                                .build());
                    }
                    if (!requests.isEmpty()) {
                        return AiMessage.from(requests);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return AiMessage.from(rawText != null ? rawText : "");
    }

    private static String extractJsonObject(String text) {
        if (text.startsWith("{") && text.endsWith("}")) {
            return text;
        }
        if (text.startsWith("```json") && text.endsWith("```") && text.length() > 10) {
            return text.substring(7, text.length() - 3).trim();
        }
        return null;
    }

    private static String serializeSchema(JsonObjectSchema schema) {
        if (schema == null || schema.properties() == null || schema.properties().isEmpty()) {
            return "{}";
        }
        try {
            ObjectNode root = MAPPER.createObjectNode();
            for (Map.Entry<String, JsonSchemaElement> entry : schema.properties().entrySet()) {
                ObjectNode prop = MAPPER.createObjectNode();
                JsonSchemaElement el = entry.getValue();
                if (el instanceof JsonStringSchema s) {
                    prop.put("type", "string");
                    if (s.description() != null) {
                        prop.put("description", s.description());
                    }
                } else if (el instanceof JsonIntegerSchema i) {
                    prop.put("type", "integer");
                    if (i.description() != null) {
                        prop.put("description", i.description());
                    }
                } else if (el instanceof JsonNumberSchema n) {
                    prop.put("type", "number");
                    if (n.description() != null) {
                        prop.put("description", n.description());
                    }
                } else if (el instanceof JsonBooleanSchema b) {
                    prop.put("type", "boolean");
                    if (b.description() != null) {
                        prop.put("description", b.description());
                    }
                } else {
                    prop.put("type", "string");
                }
                root.set(entry.getKey(), prop);
            }
            return MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            return "{}";
        }
    }
}
