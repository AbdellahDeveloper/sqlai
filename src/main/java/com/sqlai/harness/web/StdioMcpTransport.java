package com.sqlai.harness.web;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

final class StdioMcpTransport implements McpTransport {
    private final Process process;
    private final BufferedReader reader;
    private final BufferedWriter writer;

    StdioMcpTransport(List<String> command) throws IOException {
        var directory = Files.createTempDirectory("sqlai-search-");
        directory.toFile().deleteOnExit();
        var builder = new ProcessBuilder(command).directory(directory.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.environment().keySet().removeIf(key -> key.toUpperCase(java.util.Locale.ROOT)
                .matches(".*(TOKEN|SECRET|PASSWORD|API_KEY|CLOUDFLARE).*"));
        process = builder.start();
        reader = process.inputReader(StandardCharsets.UTF_8);
        writer = process.outputWriter(StandardCharsets.UTF_8);
    }

    @Override
    public JsonNode exchange(JsonNode message) throws Exception {
        writer.write(message.toString());
        writer.write('\n');
        writer.flush();
        if (!message.has("id")) {
            return null;
        }
        String line;
        while ((line = reader.readLine()) != null && line.length() <= LIMIT) {
            var result = response(line, message.get("id").asInt());
            if (result != null) {
                return result;
            }
        }
        throw new IOException("Local MCP server did not respond. Check its installation.");
    }

    @Override
    public void close() {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }
}
