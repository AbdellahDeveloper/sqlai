package com.sqlai.harness.tools;

import com.sqlai.core.ui.components.tableview.model.QueryResult;
import java.util.StringJoiner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

final class ToolArgs {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ToolArgs() {
    }

    static JsonNode parse(String json) {
        try {
            if (json == null || json.isBlank()) {
                return MAPPER.createObjectNode();
            }
            return MAPPER.readTree(json);
        } catch (Exception e) {
            return MAPPER.createObjectNode();
        }
    }

    static String str(JsonNode node, String field) {
        JsonNode val = node.get(field);
        return (val != null && !val.isNull()) ? val.asText("") : "";
    }

    static String formatResult(QueryResult result, int limit) {
        var header = new StringJoiner("\t");
        result.columns().forEach(column -> header.add(column.getName()));
        var text = new StringBuilder(header.toString()).append('\n');
        for (var row : result.rows()) {
            var values = new StringJoiner("\t");
            row.getValues().forEach(value -> values.add(value == null ? "NULL"
                    : value.toString().replace('\t', ' ').replace('\n', ' ')));
            text.append(values).append('\n');
            if (text.length() >= 24000) {
                return text.substring(0, 24000) + "[truncated]";
            }
        }
        return text + "[rows=" + result.rows().size() + ", limit=" + limit + "]";
    }
}
