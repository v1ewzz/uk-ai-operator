package ru.ukai.ukai.common;

import java.util.Set;

/** Статусы заявки: создаёт канал, ведёт целевая система/журнал (ТЗ §6). */
public final class Statuses {

    public static final String NEW = "new";
    public static final String IN_PROGRESS = "in_progress";
    public static final String WAITING = "waiting";
    public static final String DONE = "done";
    public static final String REJECTED = "rejected";

    public static final Set<String> ALL = Set.of(NEW, IN_PROGRESS, WAITING, DONE, REJECTED);

    public static String displayName(String status) {
        return switch (status) {
            case NEW -> "Новая";
            case IN_PROGRESS -> "В работе";
            case WAITING -> "Ожидает";
            case DONE -> "Выполнена";
            case REJECTED -> "Отклонена";
            default -> status;
        };
    }

    private Statuses() {
    }
}
