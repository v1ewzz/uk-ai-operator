package ru.ukai.ukai.channel.max;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Защита от повторной доставки одного и того же события MAX (long polling после сбоя,
 * повтор webhook): обработка идемпотентна по идентификатору сообщения.
 */
public final class UpdateDeduplicator {

    private final Map<String, Boolean> seen;

    public UpdateDeduplicator(int capacity) {
        this.seen = new LinkedHashMap<>(16, 0.75f, false) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > capacity;
            }
        };
    }

    /** true — событие видим впервые (или идентификатора нет) и его нужно обработать. */
    public synchronized boolean firstTime(String key) {
        if (key == null || key.isBlank()) {
            return true;
        }
        return seen.put(key, Boolean.TRUE) == null;
    }
}
