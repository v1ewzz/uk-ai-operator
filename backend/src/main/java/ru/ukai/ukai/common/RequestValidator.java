package ru.ukai.ukai.common;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Проверка канонической заявки перед приёмом (ТЗ §6: «проверить структуру
 * и обязательные поля»). Отдельный валидатор вместо Bean Validation —
 * сообщения об ошибках понятны разработчикам каналов.
 */
@Component
public class RequestValidator {

    public void validate(CanonicalRequest request) {
        List<String> errors = new ArrayList<>();

        if (request.source() == null || request.source().isBlank()) {
            errors.add("Поле source обязательно (например: max, phone)");
        } else if (!Channels.ALL.contains(request.source())) {
            errors.add("Недопустимое значение source: " + request.source()
                    + ", ожидается одно из " + Channels.ALL);
        }

        if (request.externalRequestId() != null && !request.externalRequestId().isBlank()) {
            try {
                UUID.fromString(request.externalRequestId());
            } catch (IllegalArgumentException e) {
                errors.add("external_request_id должен быть UUID");
            }
        }

        if (request.category() != null && !Categories.ALL.contains(request.category())) {
            errors.add("Недопустимая категория: " + request.category() + ", ожидается одна из " + Categories.ALL);
        }

        if (request.priority() != null && !Priorities.ALL.contains(request.priority())) {
            errors.add("Недопустимый приоритет: " + request.priority() + ", ожидается один из " + Priorities.ALL);
        }

        // Показания счётчиков — отдельная категория, описание проблемы не обязательно
        boolean meterReading = Categories.METER_READING.equals(request.category());
        if (!meterReading && (request.description() == null || request.description().isBlank())) {
            errors.add("Поле description обязательно для обращения");
        }

        if (meterReading) {
            boolean hasMeterValue = request.metadata() != null && request.metadata().containsKey("meter_value");
            if (!hasMeterValue) {
                errors.add("Для показаний прибора учёта требуется metadata.meter_value");
            }
        }

        if (!errors.isEmpty()) {
            throw new InvalidRequestException(String.join("; ", errors));
        }
    }
}
