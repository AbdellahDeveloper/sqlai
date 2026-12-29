package com.sqlai.core.logging;

import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class LogStore {
    private static final LogStore SESSION = new LogStore(2000);
    private final ArrayDeque<LogEntry> entries = new ArrayDeque<>();
    private final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final int capacity;

    public static LogStore session() {
        return SESSION;
    }

    LogStore(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("Capacity must be positive");
        }
        this.capacity = capacity;
    }

    public synchronized List<LogEntry> snapshot() {
        return List.copyOf(entries);
    }

    public void add(LogEntry entry) {
        synchronized (this) {
            if (entries.size() == capacity) {
                entries.removeLast();
            }
            entries.addFirst(entry);
        }
        listeners.forEach(Runnable::run);
    }

    public void clear() {
        synchronized (this) {
            entries.clear();
        }
        listeners.forEach(Runnable::run);
    }

    public Runnable subscribe(Runnable listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }
}
