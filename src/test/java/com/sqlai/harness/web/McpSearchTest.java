package com.sqlai.harness.web;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import com.sqlai.harness.web.McpSearchProvider.Engine;
import com.sqlai.harness.tools.WebSearchTool;
import com.sqlai.harness.model.MessageRecord;
import com.sun.net.httpserver.HttpServer;

class McpSearchTest {
    @Test
    void streamableHttpSearchAndSavedSources() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var count = new AtomicInteger();
        server.createContext("/mcp", exchange -> {
            var json = McpTransport.JSON.readTree(exchange.getRequestBody());
            var method = json.path("method").asText();
            if (method.equals("notifications/initialized")) {
                exchange.sendResponseHeaders(202, -1);
                exchange.close();
                return;
            }
            String result = switch (method) {
                case "initialize" -> "{\"protocolVersion\":\"2025-06-18\"}";
                case "tools/list" -> "{\"tools\":[{\"name\":\"search\"}]}";
                case "tools/call" -> {
                    if (json.at("/params/arguments/query").asText().equals("postgres docs")
                            && json.at("/params/arguments").size() == 1) {
                        count.incrementAndGet();
                    }
                    yield "{\"content\":[{\"type\":\"text\",\"text\":\"URL: https://example.org/docs\"}]}";
                }
                default -> "{}";
            };
            String reply = "{\"jsonrpc\":\"2.0\",\"id\":" + json.get("id") + ",\"result\":" + result + "}";
            boolean stream = method.equals("tools/call");
            exchange.getResponseHeaders().add("Content-Type", stream ? "text/event-stream" : "application/json");
            byte[] data = (stream ? "data: " + reply + "\n\n" : reply).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, data.length);
            exchange.getResponseBody().write(data);
            exchange.close();
        });
        server.start();
        try {
            var provider = new McpSearchProvider(Engine.CUSTOM, "http://127.0.0.1:" + server.getAddress().getPort() + "/mcp", "search");
            provider.test();
            var tool = new WebSearchTool(provider);
            assertThrows(IllegalArgumentException.class, () -> tool.prepare("{\"query\":\"password=hidden\"}", null));
            tool.execute(tool.prepare("{\"query\":\"postgres docs\"}", null), null);
            assertEquals(1, count.get());
            assertEquals(List.of("https://example.org/docs"), MessageRecord.assistant("id", "answer", tool.sources()).sources());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsQuotaMessagesAndUnsafeEndpoints() {
        for (String endpoint : List.of("file:///temp", "http://example.com", "https://user@example.com", "https://example.com/?key=test")) {
            assertThrows(IllegalArgumentException.class, () -> new McpSearchProvider(Engine.CUSTOM, endpoint, "search"));
        }
        for (String json : List.of("{\"_meta\":{\"ai.exa/rateLimited\":true}}", "{\"structuredContent\":{\"code\":\"ip_rate_limit_exceeded\"}}")) {
            var error = assertThrows(IOException.class, () -> McpSearchProvider.extract(McpTransport.JSON.readTree(json)));
            assertEquals(McpSearchProvider.LIMIT_MESSAGE, error.getMessage());
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SQLAI_LIVE_SEARCH", matches = "true")
    void discoverHostedSearchTools() throws Exception {
        for (var engine : List.of(Engine.EXA, Engine.TAVILY)) {
            new McpSearchProvider(engine, "", "").test();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SQLAI_LIVE_SEARCH", matches = "true")
    void localSearch() throws Exception {
        var provider = new McpSearchProvider(Engine.DUCKDUCKGO, "", "");
        provider.test();
        var result = provider.search("PostgreSQL SELECT official documentation");
        assertTrue(result.contains("https://"), result.substring(0, Math.min(120, result.length())));
    }
}
