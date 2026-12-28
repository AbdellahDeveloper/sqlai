package com.sqlai.harness.web;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

final class HttpMcpTransport implements McpTransport {
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    private final URI endpoint;
    private final boolean tavily;
    private String session;
    private String version = "2025-06-18";

    HttpMcpTransport(URI endpoint, boolean tavily) {
        this.endpoint = endpoint;
        this.tavily = tavily;
    }

    @Override
    public JsonNode exchange(JsonNode message) throws Exception {
        var builder = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(18))
                .header("Accept", "application/json, text/event-stream")
                .header("User-Agent", "SQLAI/1.0")
                .header("MCP-Protocol-Version", version)
                .header("Content-Type", "application/json");
        if (session != null) {
            builder.header("Mcp-Session-Id", session);
        }
        if (tavily) {
            builder.header("X-Tavily-Access-Mode", "keyless");
        }
        var request = builder.POST(HttpRequest.BodyPublishers.ofString(message.toString())).build();
        var reply = CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (var body = reply.body()) {
            if (reply.statusCode() == 429) {
                throw new IOException(McpSearchProvider.LIMIT_MESSAGE);
            }
            if (reply.statusCode() / 100 != 2) {
                throw new IOException("Search provider returned HTTP " + reply.statusCode());
            }
            session = reply.headers().firstValue("Mcp-Session-Id").orElse(session);
            if (!message.has("id")) {
                return null;
            }
            int id = message.get("id").asInt();
            JsonNode result = null;
            if (reply.headers().firstValue("Content-Type").orElse("").contains("text/event-stream")) {
                var reader = new java.io.BufferedReader(new java.io.InputStreamReader(body, StandardCharsets.UTF_8));
                int size = 0;
                String line;
                while ((line = reader.readLine()) != null && (size += line.length()) <= LIMIT) {
                    if (line.startsWith("data:") && (result = response(line.substring(5).strip(), id)) != null) {
                        break;
                    }
                }
            } else {
                byte[] data = body.readNBytes(LIMIT + 1);
                if (data.length <= LIMIT) {
                    result = response(new String(data, StandardCharsets.UTF_8), id);
                }
            }
            if (result == null) {
                throw new IOException("Missing or oversized MCP response");
            }
            version = result.path("protocolVersion").asText(version);
            return result;
        }
    }
}
