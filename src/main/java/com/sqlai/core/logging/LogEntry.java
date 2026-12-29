package com.sqlai.core.logging;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

public record LogEntry(Instant timestamp, Logger.Level level, LogCategory category, String message, String details) {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
            .withZone(ZoneId.systemDefault());
    private static final Pattern PRIVATE = Pattern.compile(
            "(?i)(?:jdbc:|https?://)\\S+|(?:bearer\\s+|(?:password|passwd|pwd|token|secret|api[_ -]?key|authorization)[\"']?\\s*[:=]\\s*).*$|(?:cfut_|ak_|sk-|ghp_)[\\w-]{8,}");

    public LogEntry {
        message = clean(message);
        details = clean(details);
    }

    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        String safe = PRIVATE.matcher(value.replaceAll("\\p{Cc}|\\R", " ")).replaceAll("[redacted]");
        return safe.length() > 2000 ? safe.substring(0, 2000) + "…" : safe;
    }

    public String dateTime() {
        return FORMAT.format(timestamp);
    }

    public String summary() {
        return dateTime() + "  " + level + "  " + category + "  " + message + "  " + details;
    }

    public boolean matches(LogCategory selected, Logger.Level severity, String query) {
        return (selected == null || category == selected) && (severity == null || level == severity)
                && (query == null || query.isBlank() || summary().toLowerCase(Locale.ROOT).contains(query.strip().toLowerCase(Locale.ROOT)));
    }
}
