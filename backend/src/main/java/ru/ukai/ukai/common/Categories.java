package ru.ukai.ukai.common;

import java.util.Set;

/** Категории обращений (допустимые значения category канонического формата). */
public final class Categories {

    public static final String PLUMBING = "plumbing";
    public static final String HEATING = "heating";
    public static final String ELECTRICITY = "electricity";
    public static final String ELEVATOR = "elevator";
    public static final String CLEANING = "cleaning";
    public static final String ROOF = "roof";
    public static final String METER_READING = "meter_reading";
    public static final String OTHER = "other";

    public static final Set<String> ALL = Set.of(
            PLUMBING, HEATING, ELECTRICITY, ELEVATOR, CLEANING, ROOF, METER_READING, OTHER);

    public static String displayName(String category) {
        return switch (category) {
            case PLUMBING -> "Сантехника";
            case HEATING -> "Отопление";
            case ELECTRICITY -> "Электрика";
            case ELEVATOR -> "Лифт";
            case CLEANING -> "Уборка";
            case ROOF -> "Крыша";
            case METER_READING -> "Показания";
            case OTHER -> "Другое";
            case null, default -> "—";
        };
    }

    private Categories() {
    }
}
