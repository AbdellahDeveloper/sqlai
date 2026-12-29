package com.sqlai.core.logging;

import com.sqlai.harness.events.HarnessEvent;
import com.sqlai.harness.events.HarnessEventBus;
import java.sql.SQLException;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LogStoreTest {
    @Test
    void limitsAndPublishesConcurrentEntries() {
        var store = new LogStore(80);
        var updates = new AtomicInteger();
        var unsubscribe = store.subscribe(updates::incrementAndGet);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 200; i++) {
                pool.submit(() -> store.add(new LogEntry(Instant.now(), Logger.Level.INFO, LogCategory.TABLE, "Fetched", "")));
            }
        }
        assertEquals(200, updates.get());
        assertEquals(80, store.snapshot().size());
        unsubscribe.run();
        store.clear();
        assertEquals(200, updates.get());
        assertTrue(store.snapshot().isEmpty());
    }

    @Test
    void combinesFiltersAndRedactsSecrets() {
        var entry = new LogEntry(Instant.now(), Logger.Level.ERROR, LogCategory.SQL, "Query failed",
                "Orders jdbc:mysql://user:private@host/db password=private");
        assertTrue(entry.matches(LogCategory.SQL, Logger.Level.ERROR, " ORDERS "));
        assertTrue(entry.matches(null, null, entry.dateTime()));
        assertFalse(entry.matches(LogCategory.AGENT, null, ""));
        assertFalse(entry.matches(null, Logger.Level.INFO, "query"));
        assertFalse(entry.summary().contains("private"));
        assertFalse(new LogEntry(Instant.now(), Logger.Level.ERROR, LogCategory.MODEL,
                "Invalid key ak_private123", "").summary().contains("private"));
        assertFalse(new LogEntry(Instant.now(), Logger.Level.INFO, LogCategory.MODEL,
                "Authorization: Bearer private", "api_key=private").summary().contains("private"));
        String diagnostic = Logger.diagnostic(new SQLException("secret query", "42000", 456));
        assertTrue(diagnostic.contains("42000"));
        assertTrue(diagnostic.contains("456"));
        assertFalse(diagnostic.contains("secret query"));
    }

    @Test
    void componentWarningsExcludeRawPayloads() {
        var event = new ch.qos.logback.classic.spi.LoggingEvent();
        event.setLevel(ch.qos.logback.classic.Level.WARN);
        event.setLoggerName("test.component");
        event.setMessage("private diagnostic");
        var appender = new DiagnosticAppender();
        appender.start();
        appender.doAppend(event);
        appender.stop();
        var entry = LogStore.session().snapshot().getFirst();
        assertEquals(Logger.Level.WARNING, entry.level());
        assertEquals("test.component", entry.details());
        assertFalse(entry.summary().contains("private diagnostic"));
    }

    @Test
    void toolEventsNeverIncludeQueryResults() {
        var bus = new HarnessEventBus();
        bus.publish(new HarnessEvent.ToolCallCompleted("chat", "call", "run_select", "sensitive row", HarnessEvent.ToolStatus.DONE, 450));
        var entry = LogStore.session().snapshot().getFirst();
        assertEquals(LogCategory.SQL, entry.category());
        assertTrue(entry.details().contains("450 ms"));
        assertFalse(entry.summary().contains("sensitive row"));
    }
}
