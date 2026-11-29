package ru.ukai.ukai.common;

import java.util.Set;

/** Приоритеты обращения. */
public final class Priorities {

    public static final String LOW = "low";
    public static final String NORMAL = "normal";
    public static final String HIGH = "high";
    public static final String EMERGENCY = "emergency";

    public static final Set<String> ALL = Set.of(LOW, NORMAL, HIGH, EMERGENCY);

    public static String displayName(String priority) {
        return switch (priority) {
            case LOW -> "Низкий";
            case NORMAL -> "Обычный";
            case HIGH -> "Высокий";
            case EMERGENCY -> "Аварийный";
            default -> priority;
        };
    }

    private Priorities() {
    }
}
