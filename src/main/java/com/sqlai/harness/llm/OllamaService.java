package com.sqlai.harness.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sqlai.harness.model.ModelConfig;
import com.sqlai.harness.model.ModelProviderType;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.ollama.OllamaStreamingChatModel;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class OllamaService {
    public static final String DEFAULT_URL = "http://localhost:11434";
    public static final int DEFAULT_CONTEXT = 8192;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final String url;
    private final String apiKey;
    private final Map<String, String> headers;

    public OllamaService(String endpoint, String key) {
        url = baseUrl(endpoint);
        apiKey = key == null ? "" : key.strip();
        headers = apiKey.isEmpty() ? Map.of() : Map.of("Authorization", "Bearer " + apiKey);
    }

    public static String baseUrl(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) return DEFAULT_URL;
        String value = endpoint.strip().replaceFirst("/+$", "").replaceFirst("/(api(/chat|/tags|/show)?|v1)$", "");
        URI uri = URI.create(value);
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || uri.getPort() > 65535 || uri.getPort() == 0
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("Invalid Ollama URL");
        }
        return value;
    }

    StreamingChatModel chat(ModelConfig model, Duration timeout) {
        var builder = OllamaStreamingChatModel.builder();
        builder.baseUrl(url);
        builder.customHeaders(headers);
        builder.modelName(model.getModelId());
        builder.numCtx(model.getContextWindow());
        builder.timeout(timeout);
        return builder.build();
    }

    public static String failure(Throwable cause) {
        for (Throwable error = cause; error != null; error = error.getCause()) {
            String message = String.valueOf(error.getMessage()).toLowerCase(java.util.Locale.ROOT);
            if (message.contains("does not support tools")) {
                return "This Ollama model cannot use tools. Disable Supports Tool Calling or choose another model.";
            }
            if (message.contains("requires more") || message.contains("out of memory")) {
                return "Ollama needs more memory. Reduce the context window or choose a smaller model.";
            }
            if (message.contains("404") || message.contains("not found")) {
                return "Model not found. Check ollama list and the server URL.";
            }
            if (message.contains("401") || message.contains("403")) {
                return "Ollama denied access. Check the API key.";
            }
            if (error instanceof java.util.concurrent.TimeoutException || error instanceof java.net.http.HttpTimeoutException) {
                return "Ollama timed out. Try loading the model first or choose a smaller model.";
            }
        }
        return "Check that Ollama is running (ollama serve) and the model is installed (ollama list).";
    }

    public List<ModelConfig> discover() {
        try {
            JsonNode models = request("tags", null).path("models");
            if (!models.isArray()) throw new IOException();
            var found = new ArrayList<ModelConfig>();
            for (JsonNode entry : models) {
                String name = entry.path("name").asText(entry.path("model").asText("")).strip();
                if (name.isEmpty() || cloud(entry) || name.endsWith(":cloud") || name.endsWith("-cloud")) continue;
                JsonNode info = request("show", name);
                if (cloud(info)) continue;
                JsonNode capabilities = info.path("capabilities");
                if (!capabilities.isEmpty() && !supports(capabilities, "completion")) continue;
                JsonNode metadata = info.path("model_info");
                String architecture = metadata.path("general.architecture").asText();
                int limit = metadata.path(architecture + ".context_length").asInt();
                found.add(ModelConfig.builder().name(name).modelId(name).provider(ModelProviderType.OLLAMA)
                        .apiUrl(url).apiKey(apiKey)
                        .contextWindow(limit > 0 ? Math.min(limit, DEFAULT_CONTEXT) : DEFAULT_CONTEXT)
                        .supportsTools(supports(capabilities, "tools")).build());
            }
            return found;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Ollama discovery cancelled.");
        } catch (IOException e) {
            throw new IllegalStateException("Cannot reach Ollama. Start ollama serve and check the server URL.", e);
        }
    }

    private static boolean cloud(JsonNode node) {
        return !node.path("remote_host").asText("").isBlank() || !node.path("remote_model").asText("").isBlank();
    }

    private static boolean supports(JsonNode capabilities, String feature) {
        for (JsonNode capability : capabilities) {
            if (feature.equals(capability.asText())) return true;
        }
        return false;
    }

    private JsonNode request(String path, String model) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(url + "/api/" + path)).timeout(Duration.ofSeconds(10));
        headers.forEach(request::header);
        if (model != null) {
            request.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("model", model))));
        }
        var response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return switch (response.statusCode()) {
            case 200 -> JSON.readTree(response.body());
            case 401, 403 -> throw new IllegalStateException("Ollama denied access. Check the API key.");
            case 404 -> throw new IllegalStateException("Ollama endpoint or model not found. Check the server URL.");
            default -> throw new IllegalStateException("Ollama returned HTTP " + response.statusCode());
        };
    }
}
