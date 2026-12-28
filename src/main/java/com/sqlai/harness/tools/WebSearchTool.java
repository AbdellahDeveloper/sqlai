package com.sqlai.harness.tools;

import com.sqlai.harness.web.WebSearchProvider;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;

public final class WebSearchTool implements HarnessTool {
    public static final String NAME = "web_search";
    private final WebSearchProvider provider;
    private int searches;
    private final java.util.Set<String> sources = new java.util.LinkedHashSet<>();
    private static final java.util.regex.Pattern URL = java.util.regex.Pattern.compile("https?://[^\\s<>\"'\\\\\\]]+");

    public java.util.List<String> sources() {
        return java.util.List.copyOf(sources);
    }

    public WebSearchTool(WebSearchProvider provider) {
        this.provider = provider;
    }

    public String name() {
        return NAME;
    }

    public boolean isWriteTool() {
        return false;
    }

    public ToolSpecification specification() {
        return ToolSpecification.builder().name(NAME)
                .description("Search public documentation. Never send private data, schema, SQL, rows, credentials or file contents.")
                .parameters(JsonObjectSchema.builder().addStringProperty("query", "Short public search terms").required("query").build())
                .build();
    }

    public String prepare(String arguments, ToolExecutionContext context) {
        String query = ToolArgs.str(ToolArgs.parse(arguments), "query").strip();
        if (query.isBlank() || query.length() > 240 || query.codePoints().anyMatch(c -> Character.isISOControl(c)
                || Character.getType(c) == Character.FORMAT)
                || query.matches("(?i).*(?:@|://|[;{}]|\\b(?:password|passwd|secret|token|authorization|bearer|api[_ -]?key|jdbc)\\b|[a-z0-9_-]{35,}).*")) {
            throw new IllegalArgumentException("Use short public search terms without credentials or private data");
        }
        if (++searches > 3) {
            throw new IllegalStateException("Search limit reached for this message");
        }
        return query;
    }

    public String destination() {
        return provider.name();
    }

    public String execute(String query, ToolExecutionContext context) throws Exception {
        String result = provider.search(query);
        var matches = URL.matcher(result);
        while (sources.size() < 8 && matches.find()) {
            String url = matches.group().replaceFirst("[.,;)]+$", "");
            try {
                var uri = java.net.URI.create(url);
                if (uri.getHost() != null && uri.getUserInfo() == null && url.length() <= 2048) {
                    sources.add(url);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return result;
    }
}
