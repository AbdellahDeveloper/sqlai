package com.sqlai.harness.events;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public class HarnessEventBus {

    private final List<Consumer<HarnessEvent>> listeners = new CopyOnWriteArrayList<>();

    public AutoCloseable subscribe(Consumer<HarnessEvent> listener) {
        Objects.requireNonNull(listener, "Listener cannot be null");
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    public <T extends HarnessEvent> AutoCloseable subscribe(Class<T> eventType, Consumer<T> listener) {
        Objects.requireNonNull(eventType, "Event type cannot be null");
        Objects.requireNonNull(listener, "Listener cannot be null");
        Consumer<HarnessEvent> wrapper = event -> {
            if (eventType.isInstance(event)) {
                listener.accept(eventType.cast(event));
            }
        };
        listeners.add(wrapper);
        return () -> listeners.remove(wrapper);
    }

    public AutoCloseable subscribeTimeline(java.util.function.BiConsumer<String, TimelineItem> listener) {
        var streams = new java.util.concurrent.ConcurrentHashMap<String, StringBuffer>();
        return subscribe(event -> {
            String chat = event.conversationId();
            if (event instanceof HarnessEvent.TokenStreamed token) {
                streams.computeIfAbsent(chat, key -> new StringBuffer()).append(token.token());
                return;
            }
            var item = TimelineItem.from(event);
            if (item == null) {
                return;
            }
            var partial = streams.remove(chat);
            if (partial != null) {
                String text = partial.toString();
                if (item instanceof TimelineItem.Assistant assistant) {
                    if (assistant.text().isBlank()) {
                        item = new TimelineItem.Assistant(text, assistant.sources(), assistant.intermediate());
                    }
                } else if (!text.isBlank()) {
                    listener.accept(chat, new TimelineItem.Assistant(text, List.of(), true));
                }
            }
            listener.accept(chat, item);
        });
    }

    public void publish(HarnessEvent event) {
        Objects.requireNonNull(event, "Event cannot be null");
        var logger = System.getLogger(HarnessEventBus.class.getName());
        switch (event) {
            case HarnessEvent.RunStarted start -> logger.log(System.Logger.Level.INFO, "Agent started in {0}", start.mode());
            case HarnessEvent.ToolCallCompleted tool -> logger.log(System.Logger.Level.INFO,
                    "Tool {0} status={1} duration={2}ms", tool.toolName().replaceAll("[^a-zA-Z0-9_]", ""), tool.status(), tool.durationMs());
            case HarnessEvent.RunFinished end -> logger.log(System.Logger.Level.INFO,
                    "Agent finished steps={0} cancelled={1}", end.stepsExecuted(), end.cancelled());
            case HarnessEvent.AgentError error -> logger.log(System.Logger.Level.WARNING,
                    "Agent error {0}", error.cause() == null ? "run limit" : error.cause().getClass().getSimpleName());
            default -> { }
        }
        for (Consumer<HarnessEvent> listener : listeners) {
            listener.accept(event);
        }
    }
}
