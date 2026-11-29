package ru.ukai.ukai.routing;

import java.util.List;

/**
 * Соответствие полей канала полям канонического формата
 * (экран «Маршрутизация»: client_name → resident.name и т.д.).
 */
public record FieldMapping(List<FieldRule> fields) {

    public record FieldRule(String from, String to, boolean required) {
    }
}
