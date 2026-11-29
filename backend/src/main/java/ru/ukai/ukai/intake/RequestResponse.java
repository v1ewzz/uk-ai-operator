package ru.ukai.ukai.intake;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.Map;

/** Ответ API по заявке — структура повторяет канонический формат (ТЗ §5). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RequestResponse(
        String externalRequestId,
        long displayNumber,
        String source,
        String status,
        String priority,
        String category,
        String description,
        Resident resident,
        Property property,
        String transcript,
        Map<String, Object> metadata,
        String assignee,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {

    public record Resident(String name, String phone, String contact) {
    }

    public record Property(String address, String apartment) {
    }
}
