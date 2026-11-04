package com.sqlai.core.ui.components.editor;

import java.util.ArrayList;
import java.util.List;

public final class SqlStatementSplitter {

    private SqlStatementSplitter() {}

    public static List<SqlStatement> split(String script) {
        List<SqlStatement> statements = new ArrayList<>();
        if (script == null) {
            return statements;
        }

        StringBuilder current = new StringBuilder();
        int line = 1;
        int startLine = 0;
        int i = 0;

        while (i < script.length()) {
            char c = script.charAt(i);
            char next = i + 1 < script.length() ? script.charAt(i + 1) : '\0';

            if (c == '-' && next == '-') {
                while (i < script.length() && script.charAt(i) != '\n') {
                    current.append(script.charAt(i));
                    i++;
                }
            } else if (c == '/' && next == '*') {
                int end = script.indexOf("*/", i + 2);
                int stop = end < 0 ? script.length() : end + 2;
                for (; i < stop; i++) {
                    char d = script.charAt(i);
                    current.append(d);
                    if (d == '\n') {
                        line++;
                    }
                }
            } else {
                if (c == ';') {
                    addIfNotEmpty(statements, current, startLine);
                    current.setLength(0);
                    startLine = 0;
                } else {
                    if (startLine == 0 && !Character.isWhitespace(c)) {
                        startLine = line;
                    }
                    current.append(c);
                }
                if (c == '\n') {
                    line++;
                }
                i++;
            }
        }
        addIfNotEmpty(statements, current, startLine);
        return statements;
    }

    private static void addIfNotEmpty(List<SqlStatement> statements, StringBuilder current, int startLine) {
        String text = current.toString().trim();
        if (startLine > 0 && !text.isEmpty()) {
            statements.add(new SqlStatement(text, startLine));
        }
    }
}
