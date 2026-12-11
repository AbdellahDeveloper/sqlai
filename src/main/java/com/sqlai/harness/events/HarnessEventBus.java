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

    public void publish(HarnessEvent event) {
        Objects.requireNonNull(event, "Event cannot be null");
        for (Consumer<HarnessEvent> listener : listeners) {
            listener.accept(event);
        }
    }
}
