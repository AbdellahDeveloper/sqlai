package com.sqlai.harness.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;

interface McpTransport extends AutoCloseable {
    ObjectMapper JSON = new ObjectMapper();
    int LIMIT = 1024 * 1024;

    JsonNode exchange(JsonNode message) throws Exception;

    default JsonNode response(String line, int id) throws IOException {
        var response = JSON.readTree(line);
        if (response == null || response.path("id").asInt(-1) != id) {
            return null;
        }
        if (!response.has("result") || response.has("error")) {
            throw new IOException("MCP request failed. Check the endpoint and available search tools.");
        }
        return response.get("result");
    }

    @Override
    default void close() throws IOException {
    }
}
