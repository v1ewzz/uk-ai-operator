package ru.ukai.ukai.delivery;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import ru.ukai.ukai.common.NotFoundException;
import ru.ukai.ukai.intake.IntakeResult;
import ru.ukai.ukai.intake.RequestRepository;
import ru.ukai.ukai.intake.RequestRow;
import ru.ukai.ukai.routing.FieldMapping;
import ru.ukai.ukai.routing.RoutingRuleRow;
import ru.ukai.ukai.routing.RoutingService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Интеграционный слой (ТЗ §6): принимает заявку канала, проверяет
 * обязательные поля по маппингу, определяет назначение по правилам
 * маршрутизации, передаёт и журналирует результат.
 */
@Service
public class DeliveryService {

    private static final Logger log = LoggerFactory.getLogger(DeliveryService.class);
    private static final int MAX_AUTO_RETRIES = 5;

    private final RoutingService routing;
    private final DeliveryRepository deliveries;
    private final RequestRepository requests;
    private final Map<String, Destination> destinations = new HashMap<>();

    public DeliveryService(RoutingService routing, DeliveryRepository deliveries,
                           RequestRepository requests, List<Destination> destinationBeans) {
        this.routing = routing;
        this.deliveries = deliveries;
        this.requests = requests;
        destinationBeans.forEach(d -> destinations.put(d.key(), d));
    }

    /** Маршрутизация заявки по всем включённым правилам её канала. */
    public List<IntakeResult.DeliverySummary> route(RequestRow request) {
        List<IntakeResult.DeliverySummary> summaries = new ArrayList<>();
        for (RoutingRuleRow rule : routing.listRules()) {
            if (!rule.isEnabled() || !rule.getSource().equals(request.getSource())) {
                continue;
            }
            summaries.add(deliverOnce(request, rule));
        }
        return summaries;
    }

    /** Ручной и автоматический повтор: сериализуем, чтобы не гонять одну доставку параллельно. */
    public synchronized IntakeResult.DeliverySummary retry(long deliveryId) {
        DeliveryRow delivery = deliveries.findById(deliveryId)
                .orElseThrow(() -> new NotFoundException("Доставка не найдена: " + deliveryId));
        RequestRow request = requests.findById(delivery.getRequestId())
                .orElseThrow(() -> new NotFoundException("Заявка не найдена: " + delivery.getRequestId()));
        RoutingRuleRow rule = new RoutingRuleRow();
        rule.setSource(request.getSource());
        rule.setDestination(delivery.getDestination());
        rule.setFieldMapping(routing.findBySource(request.getSource())
                .map(RoutingRuleRow::getFieldMapping).orElse(null));
        return deliverOnce(request, rule, delivery.getId(), delivery.getAttempts());
    }

    private IntakeResult.DeliverySummary deliverOnce(RequestRow request, RoutingRuleRow rule) {
        long deliveryId = deliveries.insert(request.getId(), rule.getDestination());
        return deliverOnce(request, rule, deliveryId, 0);
    }

    private IntakeResult.DeliverySummary deliverOnce(RequestRow request, RoutingRuleRow rule,
                                                     long deliveryId, int attemptsSoFar) {
        int attempt = attemptsSoFar + 1;
        DeliveryResult result = executeDelivery(request, rule, attempt);
        deliveries.updateStatus(deliveryId,
                result.success() ? "success" : "error",
                result.errorText(), attempt);
        log.debug("Доставка #{} заявки #{} в {}: {}", deliveryId, request.getSeq(),
                rule.getDestination(), result.success() ? "успешно" : result.errorText());
        return new IntakeResult.DeliverySummary(rule.getDestination(),
                result.success() ? "success" : "error", result.errorText());
    }

    private DeliveryResult executeDelivery(RequestRow request, RoutingRuleRow rule, int attempt) {
        // Проверка обязательных полей по маппингу маршрутизации
        String missing = findMissingRequired(request, rule);
        if (missing != null) {
            return DeliveryResult.fail(missing);
        }
        Destination destination = destinations.get(rule.getDestination());
        if (destination == null) {
            return DeliveryResult.fail("Неизвестное назначение: " + rule.getDestination());
        }
        try {
            return destination.deliver(request, attempt);
        } catch (Exception e) {
            log.error("Ошибка адаптера назначения {}", rule.getDestination(), e);
            return DeliveryResult.fail("Ошибка доставки: " + e.getMessage());
        }
    }

    private String findMissingRequired(RequestRow request, RoutingRuleRow rule) {
        FieldMapping mapping = rule.parsedMapping();
        for (FieldMapping.FieldRule f : mapping.fields()) {
            if (!f.required()) {
                continue;
            }
            String value = fieldValue(request, f.from());
            if (value == null || value.isBlank()) {
                return "Обязательное поле «" + f.from() + "» не заполнено";
            }
        }
        return null;
    }

    private String fieldValue(RequestRow row, String from) {
        return switch (from) {
            case "client_name" -> row.getResidentName();
            case "phone" -> row.getResidentPhone();
            case "address" -> row.getAddress();
            case "apartment" -> row.getApartment();
            case "description" -> row.getDescription();
            case "category" -> row.getCategory();
            default -> null;
        };
    }

    /** Повторный запуск сбойных доставок по расписанию (ТЗ §6: журнал повторов). */
    @Scheduled(fixedDelay = 60_000)
    public void retryFailedAutomatically() {
        for (DeliveryRow d : deliveries.failedForRetry(MAX_AUTO_RETRIES, 5)) {
            try {
                retry(d.getId());
            } catch (Exception e) {
                log.warn("Автоповтор доставки #{} не удался: {}", d.getId(), e.getMessage());
            }
        }
    }
}
