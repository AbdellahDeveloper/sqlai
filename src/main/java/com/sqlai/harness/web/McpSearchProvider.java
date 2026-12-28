package com.sqlai.harness.web;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class McpSearchProvider implements WebSearchProvider {
    static final String LIMIT_MESSAGE = "Free search limit reached. Try again later or choose another search provider.";
    public enum Engine {
        EXA("Exa", "web_search_exa", "https://mcp.exa.ai/mcp", "numResults"),
        TAVILY("Tavily", "tavily_search", "https://mcp.tavily.com/mcp/", "max_results"),
        DUCKDUCKGO("DuckDuckGo · uvx", "search", "", "max_results"),
        SEARXNG("SearXNG · local MCP", "searxng_web_search", "http://127.0.0.1:8080/mcp", ""),
        CUSTOM("Custom keyless MCP", "search", "", "");

        public final String label;
        public final String tool;
        public final String url;
        private final String limit;

        Engine(String label, String tool, String url, String limit) {
            this.label = label;
            this.tool = tool;
            this.url = url;
            this.limit = limit;
        }

        public boolean configurable() {
            return this == SEARXNG || this == CUSTOM;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final Engine engine;
    private final String tool;
    private final URI endpoint;
    private final Callable<McpTransport> factory;

    public McpSearchProvider(Engine engine, String url, String tool) {
        this.engine = engine;
        this.tool = engine == Engine.CUSTOM ? tool.strip() : engine.tool;
        if (!this.tool.matches("[a-zA-Z0-9_.-]{1,80}")) {
            throw new IllegalArgumentException("Enter a valid MCP search tool name");
        }
        endpoint = URI.create(engine.configurable() ? url.strip() : engine.url);
        if (engine != Engine.DUCKDUCKGO && (endpoint.getHost() == null || endpoint.getUserInfo() != null
                || endpoint.getQuery() != null || endpoint.getFragment() != null
                || !("https".equals(endpoint.getScheme()) || ("http".equals(endpoint.getScheme())
                && List.of("localhost", "127.0.0.1", "[::1]").contains(endpoint.getHost()))))) {
            throw new IllegalArgumentException("Use a keyless HTTPS or local HTTP endpoint");
        }
        factory = engine == Engine.DUCKDUCKGO
                ? () -> new StdioMcpTransport(List.of("uvx", "duckduckgo-mcp-server==0.8.0"))
                : () -> new HttpMcpTransport(endpoint, engine == Engine.TAVILY);
    }

    public String name() {
        return engine.configurable() ? engine + " · " + endpoint + " · " + tool : engine.label;
    }

    public void test() throws Exception {
        request(null);
    }

    public String search(String query) throws Exception {
        return extract(request(query));
    }

    private JsonNode request(String query) throws Exception {
        try (var transport = factory.call()) {
            var task = new FutureTask<JsonNode>(() -> {
                call(transport, 1, "initialize", Map.of("protocolVersion", "2025-06-18", "capabilities", Map.of(),
                        "clientInfo", Map.of("name", "SQLAI", "version", "1.0")));
                call(transport, 0, "notifications/initialized", Map.of());
                if (query == null) {
                    var tools = call(transport, 2, "tools/list", Map.of());
                    for (var item : tools.path("tools")) {
                        if (tool.equals(item.path("name").asText())) {
                            return tools;
                        }
                    }
                    throw new IOException("Search tool not available on this endpoint");
                }
                var args = McpTransport.JSON.createObjectNode().put("query", query);
                if (!engine.limit.isEmpty()) {
                    args.put(engine.limit, 5);
                }
                return call(transport, 2, "tools/call", Map.of("name", tool, "arguments", args));
            });
            Thread.startVirtualThread(task);
            try {
                return task.get(35, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                throw new IOException("Search provider timed out");
            } catch (java.util.concurrent.ExecutionException e) {
                throw new IOException("MCP connection failed: " + e.getCause().getMessage());
            } finally {
                task.cancel(true);
            }
        }
    }

    private JsonNode call(McpTransport transport, int id, String method, Map<String, ?> params) throws Exception {
        var message = McpTransport.JSON.createObjectNode().put("jsonrpc", "2.0").put("method", method);
        if (id > 0) {
            message.put("id", id);
        }
        message.set("params", McpTransport.JSON.valueToTree(params));
        return transport.exchange(message);
    }

    static String extract(JsonNode result) throws IOException {
        if (result.at("/_meta/ai.exa~1rateLimited").asBoolean()
                || result.at("/structuredContent/code").asText().contains("rate_limit")
                || result.at("/content/0/text").asText().contains("ip_rate_limit_exceeded")) {
            throw new IOException(LIMIT_MESSAGE);
        }
        if (result.path("isError").asBoolean()) {
            throw new IOException("Search failed. Check the selected provider.");
        }
        var output = new StringBuilder();
        for (var item : result.path("content")) {
            if ("text".equals(item.path("type").asText())) {
                output.append(item.path("text").asText()).append('\n');
            }
        }
        if (output.isEmpty() && result.has("structuredContent")) {
            output.append(result.get("structuredContent"));
        }
        if (output.toString().isBlank()) {
            throw new IOException("No search results returned");
        }
        return output.substring(0, Math.min(output.length(), 12000));
    }
}
