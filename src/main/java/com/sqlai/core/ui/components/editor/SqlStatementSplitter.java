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
        int n = script.length();
        int line = 1;
        int startLine = 0; // 0 = l'instruction courante n'a pas encore commencé
        int i = 0;

        while (i < n) {
            char c = script.charAt(i);
            char next = i + 1 < n ? script.charAt(i + 1) : '\0';

            if (c == '-' && next == '-') {
                // Commentaire de ligne : on saute jusqu'à la fin de la ligne.
                // Il n'est gardé que s'il est À L'INTÉRIEUR d'une instruction déjà commencée.
                int start = i;
                while (i < n && script.charAt(i) != '\n') {
                    i++;
                }
                if (startLine != 0) {
                    current.append(script, start, i);
                }
            } else if (c == '/' && next == '*') {
                // Commentaire de bloc (même règle : gardé seulement à l'intérieur d'une instruction)
                int end = script.indexOf("*/", i + 2);
                int stop = end < 0 ? n : end + 2;
                for (; i < stop; i++) {
                    char d = script.charAt(i);
                    if (startLine != 0) {
                        current.append(d);
                    }
                    if (d == '\n') {
                        line++;
                    }
                }
            } else if (c == '\'' || c == '"' || c == '`') {
                // Chaîne ou identifiant entre guillemets : tout ce qu'il y a dedans
                // (;  --  /*) est du texte ordinaire, jamais un séparateur ni un commentaire.
                if (startLine == 0) {
                    startLine = line;
                }
                int start = i;
                i++;
                while (i < n) {
                    char d = script.charAt(i);
                    if (d == '\n') {
                        line++;
                    }
                    if (d == '\\' && c != '`' && i + 1 < n) {
                        // séquence d'échappement (\' ou \") : on saute le caractère suivant
                        if (script.charAt(i + 1) == '\n') {
                            line++;
                        }
                        i += 2;
                        continue;
                    }
                    i++;
                    if (d == c) {
                        break; // guillemet fermant (un '' doublé = deux chaînes collées, ça marche aussi)
                    }
                }
                current.append(script, start, i);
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