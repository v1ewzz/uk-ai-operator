package ru.ukai.ukai.routing;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/** Настройки маршрутизации: канал → назначение (экран «Маршрутизация»). */
@Service
public class RoutingService {

    private final RoutingRepository repository;
    private final ObjectMapper objectMapper;

    public RoutingService(RoutingRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public List<RoutingRuleRow> listRules() {
        return repository.findAll();
    }

    public java.util.Optional<RoutingRuleRow> findBySource(String source) {
        return repository.findBySource(source);
    }

    public RoutingRuleRow update(String source, String destination, boolean enabled,
                                 Map<String, Object> fieldMapping) {
        RoutingRuleRow existing = repository.findBySource(source)
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный канал: " + source));
        existing.setDestination(destination);
        existing.setEnabled(enabled);
        existing.setFieldMapping(toJson(fieldMapping));
        repository.update(existing);
        return existing;
    }

    public boolean isDatabaseEnabled() {
        // БД — источник истины всегда включена по умолчанию (Вариант B из ТЗ §6)
        return true;
    }

    private String toJson(Map<String, Object> mapping) {
        try {
            return objectMapper.writeValueAsString(mapping);
        } catch (Exception e) {
            throw new IllegalArgumentException("Не удалось сохранить соответствие полей: " + e.getMessage());
        }
    }
}
