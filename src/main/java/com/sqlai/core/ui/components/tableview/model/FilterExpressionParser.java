package com.sqlai.core.ui.components.tableview.model;

import com.sqlai.core.ui.components.tableview.dialect.DatabaseDialectStrategy;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public final class FilterExpressionParser {

    private static final char LIKE_ESCAPE_CHAR = '!';

    private FilterExpressionParser() {
    }

    public static String parse(String rawInput, List<String> availableColumns, DatabaseDialectStrategy dialect) {
        if (rawInput == null || rawInput.isBlank() || availableColumns == null || availableColumns.isEmpty()) {
            return "";
        }

        List<Token> tokens = tokenize(rawInput.trim());
        if (tokens.isEmpty()) {
            return "";
        }

        Parser parser = new Parser(tokens, availableColumns, dialect);
        return parser.parseExpr();
    }

    private static List<Token> tokenize(String input) {
        List<Token> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        int len = input.length();

        for (int i = 0; i < len; i++) {
            char c = input.charAt(i);
            if (c == '\\' && i + 1 < len) {
                current.append(c).append(input.charAt(++i));
                continue;
            }
            if (c == '"') {
                inQuotes = !inQuotes;
                current.append(c);
                continue;
            }
            if (!inQuotes) {
                if (c == '(') {
                    flushClause(current, tokens);
                    tokens.add(new Token(TokenType.LPAREN, "("));
                    continue;
                }
                if (c == ')') {
                    flushClause(current, tokens);
                    tokens.add(new Token(TokenType.RPAREN, ")"));
                    continue;
                }
                if (matchesOperatorWord(input, i, "and")) {
                    flushClause(current, tokens);
                    tokens.add(new Token(TokenType.AND, "and"));
                    i += 2;
                    continue;
                }
                if (matchesOperatorWord(input, i, "or")) {
                    flushClause(current, tokens);
                    tokens.add(new Token(TokenType.OR, "or"));
                    i += 1;
                    continue;
                }
            }
            current.append(c);
        }
        flushClause(current, tokens);
        return tokens;
    }

    private static boolean matchesOperatorWord(String input, int index, String word) {
        int end = index + word.length();
        if (end > input.length()) {
            return false;
        }
        if (!input.regionMatches(true, index, word, 0, word.length())) {
            return false;
        }
        boolean startBoundary = index == 0
                || Character.isWhitespace(input.charAt(index - 1))
                || input.charAt(index - 1) == '('
                || input.charAt(index - 1) == ')'
                || input.charAt(index - 1) == '"';
        boolean endBoundary = end == input.length()
                || Character.isWhitespace(input.charAt(end))
                || input.charAt(end) == '('
                || input.charAt(end) == ')'
                || input.charAt(end) == '"';
        return startBoundary && endBoundary;
    }

    private static void flushClause(StringBuilder current, List<Token> tokens) {
        String text = current.toString().trim();
        current.setLength(0);
        if (!text.isEmpty()) {
            tokens.add(new Token(TokenType.CLAUSE, text));
        }
    }

    private static String buildClauseSql(String text, List<String> availableColumns, DatabaseDialectStrategy dialect) {
        ColumnFilter columnFilter = tryParseColumnFilter(text);
        if (columnFilter != null) {
            return buildForColumns(List.of(columnFilter.column()), columnFilter.filter(), dialect);
        }
        return buildForColumns(availableColumns, text, dialect);
    }

    private static String buildForColumns(List<String> columns, String filterText, DatabaseDialectStrategy dialect) {
        List<String> keywords = splitKeywords(filterText);
        if (keywords.isEmpty()) {
            return "";
        }

        List<String> predicates = new ArrayList<>();
        for (String keyword : keywords) {
            String sqlPattern = toSqlLikePattern(keyword);
            for (String col : columns) {
                predicates.add(dialect.buildLikePredicate(col, sqlPattern, LIKE_ESCAPE_CHAR));
            }
        }
        return String.join(" OR ", predicates);
    }

    private static ColumnFilter tryParseColumnFilter(String segment) {
        int colonIdx = findUnquotedColon(segment);
        if (colonIdx <= 0) {
            return null;
        }
        String rawCol = segment.substring(0, colonIdx).trim();
        String rawFilter = segment.substring(colonIdx + 1).trim();

        if (!isQuoted(rawCol)) {
            return null;
        }
        String colName = unquote(rawCol);
        if (colName.isEmpty()) {
            return null;
        }
        String filterVal = isQuoted(rawFilter) ? unquote(rawFilter) : rawFilter;
        return new ColumnFilter(colName, filterVal);
    }

    private static int findUnquotedColon(String s) {
        boolean inQuotes = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                i++;
                continue;
            }
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ':' && !inQuotes) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isQuoted(String s) {
        return s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"");
    }

    private static String unquote(String s) {
        String inner = s.substring(1, s.length() - 1);
        StringBuilder sb = new StringBuilder(inner.length());
        for (int i = 0; i < inner.length(); i++) {
            char c = inner.charAt(i);
            if (c == '\\' && i + 1 < inner.length()) {
                char next = inner.charAt(i + 1);
                if (next == '"' || next == '\\') {
                    sb.append(next);
                    i++;
                    continue;
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    static List<String> splitKeywords(String filterText) {
        List<String> keywords = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < filterText.length(); i++) {
            char c = filterText.charAt(i);
            if (c == '\\' && i + 1 < filterText.length()) {
                char next = filterText.charAt(i + 1);
                if (next == ',') {
                    current.append(',');
                } else {
                    current.append(c).append(next);
                }
                i++;
                continue;
            }
            if (c == ',') {
                String kw = current.toString().trim();
                if (!kw.isEmpty()) {
                    keywords.add(kw);
                }
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        String last = current.toString().trim();
        if (!last.isEmpty()) {
            keywords.add(last);
        }
        return keywords;
    }

    static String toSqlLikePattern(String keyword) {
        StringBuilder sb = new StringBuilder(keyword.length() + 2);
        boolean hasWildcard = false;

        for (int i = 0; i < keyword.length(); i++) {
            char c = keyword.charAt(i);
            if (c == '\\' && i + 1 < keyword.length()) {
                char next = keyword.charAt(i + 1);
                if (next == '*' || next == '?' || next == '\\') {
                    appendEscapedLiteral(sb, next);
                    i++;
                    continue;
                }
            }
            if (c == '*') {
                sb.append('%');
                hasWildcard = true;
            } else if (c == '?') {
                sb.append('_');
                hasWildcard = true;
            } else {
                appendEscapedLiteral(sb, c);
            }
        }

        String pattern = sb.toString();
        return hasWildcard ? pattern : "%" + pattern + "%";
    }

    private static void appendEscapedLiteral(StringBuilder sb, char c) {
        if (c == LIKE_ESCAPE_CHAR || c == '%' || c == '_') {
            sb.append(LIKE_ESCAPE_CHAR).append(c);
        } else if (c == '\'') {
            sb.append("''");
        } else {
            sb.append(c);
        }
    }

    private static final class Parser {
        private final List<Token> tokens;
        private final List<String> availableColumns;
        private final DatabaseDialectStrategy dialect;
        private int pos = 0;

        Parser(List<Token> tokens, List<String> availableColumns, DatabaseDialectStrategy dialect) {
            this.tokens = tokens;
            this.availableColumns = availableColumns;
            this.dialect = dialect;
        }

        String parseExpr() {
            List<String> terms = new ArrayList<>();
            String first = parseTerm();
            if (!first.isEmpty()) {
                terms.add(first);
            }
            while (peekType() == TokenType.OR) {
                pos++;
                String next = parseTerm();
                if (!next.isEmpty()) {
                    terms.add(next);
                }
            }
            if (terms.isEmpty()) {
                return "";
            }
            if (terms.size() == 1) {
                return terms.get(0);
            }
            return terms.stream()
                    .map(Parser::wrapIfNeeded)
                    .collect(Collectors.joining(" OR "));
        }

        private String parseTerm() {
            List<String> factors = new ArrayList<>();
            String first = parseFactor();
            if (!first.isEmpty()) {
                factors.add(first);
            }
            while (peekType() == TokenType.AND) {
                pos++;
                String next = parseFactor();
                if (!next.isEmpty()) {
                    factors.add(next);
                }
            }
            if (factors.isEmpty()) {
                return "";
            }
            if (factors.size() == 1) {
                return factors.get(0);
            }
            return factors.stream()
                    .map(Parser::wrapIfNeeded)
                    .collect(Collectors.joining(" AND "));
        }

        private String parseFactor() {
            if (peekType() == TokenType.LPAREN) {
                pos++;
                String inner = parseExpr();
                if (peekType() == TokenType.RPAREN) {
                    pos++;
                }
                return inner.isEmpty() ? "" : "(" + inner + ")";
            }
            if (peekType() == TokenType.CLAUSE) {
                Token token = tokens.get(pos++);
                return buildClauseSql(token.value(), availableColumns, dialect);
            }
            return "";
        }

        private TokenType peekType() {
            return pos < tokens.size() ? tokens.get(pos).type() : null;
        }

        private static String wrapIfNeeded(String expr) {
            if (expr.startsWith("(") && expr.endsWith(")")) {
                return expr;
            }
            return "(" + expr + ")";
        }
    }

    private enum TokenType {
        LPAREN, RPAREN, AND, OR, CLAUSE
    }

    private record Token(TokenType type, String value) {
    }

    private record ColumnFilter(String column, String filter) {
    }
}
