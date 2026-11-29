package ru.ukai.ukai.intake;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.ukai.ukai.common.CanonicalRequest;
import ru.ukai.ukai.common.InvalidRequestException;
import ru.ukai.ukai.common.RequestValidator;
import ru.ukai.ukai.common.Statuses;
import ru.ukai.ukai.delivery.DeliveryService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Приём заявки в каноническом формате от любого канала (ТЗ §6):
 * валидация → сохранение → маршрутизация в назначение → ответ каналу.
 */
@Service
public class RequestIntakeService {

    private static final Logger log = LoggerFactory.getLogger(RequestIntakeService.class);

    private final RequestRepository requests;
    private final RequestValidator validator;
    private final DeliveryService delivery;
    private final MeterReadingRepository meterReadings;
    private final ObjectMapper objectMapper;

    public RequestIntakeService(RequestRepository requests, RequestValidator validator,
                                DeliveryService delivery, MeterReadingRepository meterReadings,
                                ObjectMapper objectMapper) {
        this.requests = requests;
        this.validator = validator;
        this.delivery = delivery;
        this.meterReadings = meterReadings;
        this.objectMapper = objectMapper;
    }

    public IntakeResult submit(CanonicalRequest request) {
        validator.validate(request);

        UUID id = parseId(request.externalRequestId());
        RequestRow row = toRow(request, id);

        if (!requests.insert(row)) {
            // Повторная отправка той же заявки после сетевой ошибки — дубль не создаётся
            RequestRow existing = requests.findById(id)
                    .orElseThrow(() -> new InvalidRequestException("Заявка не найдена после дедупликации"));
            log.debug("Повторная отправка заявки {} — дубль не создан", id);
            return new IntakeResult(true, true, id, existing.getSeq(), null, List.of());
        }

        requests.addHistory(id, Statuses.NEW,
                "Заявка создана через канал " + request.source(), request.source());

        RequestRow stored = requests.findById(id).orElse(row);
        List<IntakeResult.DeliverySummary> deliveries = delivery.route(stored);
        String deliveryStatus = deliveryStatusOf(deliveries);

        if (request.category() != null && "meter_reading".equals(request.category())) {
            meterReadings.insertFromMetadata(stored);
        }

        return new IntakeResult(true, false, id, stored.getSeq(), deliveryStatus, deliveries);
    }

    private UUID parseId(String externalId) {
        if (externalId == null || externalId.isBlank()) {
            return UUID.randomUUID();
        }
        return UUID.fromString(externalId);
    }

    private RequestRow toRow(CanonicalRequest request, UUID id) {
        RequestRow row = new RequestRow();
        row.setId(id);
        row.setSource(request.source());
        row.setStatus(Statuses.NEW);
        row.setPriority(request.priority() != null ? request.priority() : "normal");
        row.setCategory(request.category());
        row.setDescription(request.description());
        row.setCreatedAt(request.createdAt());
        if (request.resident() != null) {
            row.setResidentName(request.resident().name());
            row.setResidentPhone(request.resident().phone());
            row.setResidentContact(request.resident().contact());
        }
        if (request.property() != null) {
            row.setAddress(request.property().address());
            row.setApartment(request.property().apartment());
        }
        if (request.transcript() != null && request.transcript().fullText() != null) {
            row.setTranscript(request.transcript().fullText());
        }
        Map<String, Object> metadata = request.metadata() == null
                ? Map.of() : request.metadata();
        if (request.attachments() != null && !request.attachments().isEmpty()) {
            metadata = new java.util.HashMap<>(metadata);
            metadata.put("attachments", request.attachments());
        }
        row.setMetadata(toJson(metadata));
        Object sessionId = metadata.get("channel_session_id");
        row.setChannelSessionId(sessionId != null ? String.valueOf(sessionId) : null);
        return row;
    }

    private String deliveryStatusOf(List<IntakeResult.DeliverySummary> deliveries) {
        if (deliveries.isEmpty()) {
            return "none";
        }
        boolean anyError = deliveries.stream().anyMatch(d -> "error".equals(d.status()));
        return anyError ? "error" : "success";
    }

    private String toJson(Map<String, Object> metadata) {
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (Exception e) {
            return "{}";
        }
    }

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };
}
