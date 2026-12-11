package com.sqlai.harness.tools;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;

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

    static String formatResultSet(ResultSet rs, int maxRows) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        int cols = meta.getColumnCount();
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= cols; i++) {
            if (i > 1) {
                sb.append('\t');
            }
            sb.append(meta.getColumnLabel(i));
        }
        sb.append('\n');

        int count = 0;
        boolean truncated = false;
        while (rs.next()) {
            if (count >= maxRows) {
                truncated = true;
                break;
            }
            for (int i = 1; i <= cols; i++) {
                if (i > 1) {
                    sb.append('\t');
                }
                Object val = rs.getObject(i);
                sb.append(val != null ? val.toString().replace('\t', ' ').replace('\n', ' ') : "NULL");
            }
            sb.append('\n');
            count++;
        }
        sb.append("\n[rows=").append(count).append(", truncated=").append(truncated).append(']');
        return sb.toString();
    }
}
