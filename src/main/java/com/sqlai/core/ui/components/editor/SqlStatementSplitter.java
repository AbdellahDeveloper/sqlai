package com.sqlai.core.ui.components.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class SqlStatementSplitter {

    // CREATE <type> ... : on regarde le premier mot "type d'objet" pour savoir si c'est une routine
    private static final Set<String> ROUTINE_TYPES = Set.of("PROCEDURE", "FUNCTION", "TRIGGER", "EVENT");
    private static final Set<String> OTHER_TYPES = Set.of(
            "TABLE", "DATABASE", "SCHEMA", "VIEW", "INDEX", "UNIQUE", "USER", "ROLE", "SEQUENCE", "TYPE");

    // Mots qui ouvrent un bloc fermé par END (END, END IF, END LOOP, END WHILE, END REPEAT, END CASE)
    private static final Set<String> BLOCK_OPENERS = Set.of("BEGIN", "IF", "CASE", "LOOP", "WHILE", "REPEAT");
    private static final Set<String> END_FOLLOWERS = Set.of("IF", "CASE", "LOOP", "WHILE", "REPEAT");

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

        // État de l'instruction courante (remis à zéro à chaque ';' qui la termine)
        int wordCount = 0;
        boolean startsWithCreate = false;
        boolean typeDecided = false;
        boolean routine = false; // CREATE PROCEDURE / FUNCTION / TRIGGER / EVENT
        int depth = 0;           // profondeur BEGIN ... END dans une routine
        String prevWord = null;  // mot précédent (pour reconnaître "END IF", "END LOOP"...)

        while (i < n) {
            char c = script.charAt(i);
            char next = i + 1 < n ? script.charAt(i + 1) : '\0';

            if (c == '-' && next == '-') {
                // Commentaire de ligne : gardé seulement à l'intérieur d'une instruction commencée
                int start = i;
                while (i < n && script.charAt(i) != '\n') {
                    i++;
                }
                if (startLine != 0) {
                    current.append(script, start, i);
                }
            } else if (c == '/' && next == '*') {
                // Commentaire de bloc (même règle)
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
                // Chaîne ou identifiant entre guillemets : jamais de séparateur ni de commentaire dedans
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
                        if (script.charAt(i + 1) == '\n') {
                            line++;
                        }
                        i += 2;
                        continue;
                    }
                    i++;
                    if (d == c) {
                        break;
                    }
                }
                current.append(script, start, i);
                prevWord = null;
            } else if (c == '$' && dollarTagEnd(script, i) > 0) {
                // PostgreSQL : $$ ... $$ ou $tag$ ... $tag$
                if (startLine == 0) {
                    startLine = line;
                }
                String tag = script.substring(i, dollarTagEnd(script, i));
                int end = script.indexOf(tag, i + tag.length());
                int stop = end < 0 ? n : end + tag.length();
                for (; i < stop; i++) {
                    char d = script.charAt(i);
                    current.append(d);
                    if (d == '\n') {
                        line++;
                    }
                }
                prevWord = null;
            } else if (Character.isLetter(c) || c == '_') {
                // Un mot (mot-clé ou identifiant)
                if (startLine == 0) {
                    startLine = line;
                }
                int start = i;
                while (i < n && (Character.isLetterOrDigit(script.charAt(i))
                        || script.charAt(i) == '_' || script.charAt(i) == '$')) {
                    i++;
                }
                String word = script.substring(start, i);
                current.append(word);
                String upper = word.toUpperCase(Locale.ROOT);

                wordCount++;
                if (wordCount == 1) {
                    startsWithCreate = upper.equals("CREATE");
                } else if (startsWithCreate && !typeDecided && wordCount <= 8) {
                    if (ROUTINE_TYPES.contains(upper)) {
                        typeDecided = true;
                        routine = true;
                    } else if (OTHER_TYPES.contains(upper)) {
                        typeDecided = true;
                    }
                }

                if (routine) {
                    if (upper.equals("END")) {
                        if (depth > 0) {
                            depth--;
                        }
                    } else if (BLOCK_OPENERS.contains(upper)
                            && !("END".equals(prevWord) && END_FOLLOWERS.contains(upper))
                            && isBlockOpener(script, i, upper)) {
                        depth++;
                    }
                }
                prevWord = upper;
            } else {
                if (c == ';') {
                    if (routine && depth > 0) {
                        // ';' à l'intérieur d'un BEGIN ... END : fait partie de la routine
                        current.append(c);
                    } else {
                        addIfNotEmpty(statements, current, startLine);
                        current.setLength(0);
                        startLine = 0;
                        wordCount = 0;
                        startsWithCreate = false;
                        typeDecided = false;
                        routine = false;
                        depth = 0;
                    }
                    prevWord = null;
                } else {
                    if (startLine == 0 && !Character.isWhitespace(c)) {
                        startLine = line;
                    }
                    current.append(c);
                    if (!Character.isWhitespace(c)) {
                        prevWord = null;
                    }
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

    /** Position juste après l'ouvreur "$tag$" qui commence en {@code pos}, ou -1 si ce n'en est pas un. */
    private static int dollarTagEnd(String s, int pos) {
        int j = pos + 1;
        if (j < s.length() && Character.isDigit(s.charAt(j))) {
            return -1; // $1, $2 : paramètres, pas des quotes
        }
        while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) {
            j++;
        }
        return j < s.length() && s.charAt(j) == '$' ? j + 1 : -1;
    }

    /** Distingue le vrai début de bloc de IF(...), IF EXISTS, IF NOT EXISTS, REPEAT(...). */
    private static boolean isBlockOpener(String s, int pos, String word) {
        if (word.equals("IF") || word.equals("REPEAT")) {
            if (nextNonSpace(s, pos) == '(') {
                return false; // fonction IF(a,b,c) ou REPEAT(str, n)
            }
        }
        if (word.equals("IF")) {
            String[] w = peekWords(s, pos, 2);
            if (w[0].equals("EXISTS") || (w[0].equals("NOT") && w[1].equals("EXISTS"))) {
                return false; // DROP ... IF EXISTS, CREATE ... IF NOT EXISTS
            }
        }
        return true;
    }

    private static char nextNonSpace(String s, int pos) {
        int j = pos;
        while (j < s.length() && Character.isWhitespace(s.charAt(j))) {
            j++;
        }
        return j < s.length() ? s.charAt(j) : '\0';
    }

    private static String[] peekWords(String s, int pos, int count) {
        String[] words = new String[count];
        int j = pos;
        for (int k = 0; k < count; k++) {
            while (j < s.length() && Character.isWhitespace(s.charAt(j))) {
                j++;
            }
            int start = j;
            while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) {
                j++;
            }
            words[k] = s.substring(start, j).toUpperCase(Locale.ROOT);
        }
        return words;
    }

    private static void addIfNotEmpty(List<SqlStatement> statements, StringBuilder current, int startLine) {
        String text = current.toString().trim();
        if (startLine > 0 && !text.isEmpty()) {
            statements.add(new SqlStatement(text, startLine));
        }
    }
}