package ru.ukai.ukai.common;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Канонический формат заявки — единый контракт обоих каналов (ТЗ §5).
 * Оба канала формируют одинаковую структуру и передают её в интеграционный слой;
 * ни один канал не привязан к конкретной CRM или способу хранения.
 */
public record CanonicalRequest(
        String externalRequestId,
        String source,
        OffsetDateTime createdAt,
        Resident resident,
        Property property,
        String category,
        String description,
        String priority,
        Transcript transcript,
        List<Attachment> attachments,
        Map<String, Object> metadata
) {

    public record Resident(String name, String phone, String contact) {
    }

    public record Property(String address, String apartment) {
    }

    public record Transcript(List<Turn> turns, String fullText) {
    }

    public record Turn(String speaker, String text, OffsetDateTime at) {
    }

    public record Attachment(String name, String type, String url) {
    }
}
