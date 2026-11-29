package ru.ukai.ukai.intake;

import java.util.List;
import java.util.UUID;

/**
 * Ответ интеграционного слоя каналу: заявка принята или ошибка,
 * создана она была впервые или это повторная отправка (дедупликация).
 */
public record IntakeResult(
        boolean accepted,
        boolean duplicate,
        UUID externalRequestId,
        long displayNumber,
        String deliveryStatus,
        List<DeliverySummary> deliveries
) {

    public record DeliverySummary(String destination, String status, String errorText) {
    }
}
