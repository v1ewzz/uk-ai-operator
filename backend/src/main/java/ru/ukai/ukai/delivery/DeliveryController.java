package ru.ukai.ukai.delivery;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.ukai.ukai.common.PagedResult;
import ru.ukai.ukai.intake.IntakeResult;

import java.util.Map;

/** Журнал доставок интеграционного слоя (экран «Доставка»). */
@RestController
@RequestMapping("/api/v1/deliveries")
public class DeliveryController {

    private final DeliveryService service;
    private final DeliveryRepository repository;

    public DeliveryController(DeliveryService service, DeliveryRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    @GetMapping
    public PagedResult<DeliveryRow> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        return new PagedResult<>(repository.search(status, safePage, safeSize),
                repository.count(status), safePage, safeSize);
    }

    @GetMapping("/summary")
    public Map<String, Long> summary() {
        return Map.of(
                "all", repository.count(null),
                "success", repository.count("success"),
                "error", repository.count("error"),
                "pending", repository.count("pending"));
    }

    /** Кнопка «Повторить» в журнале доставок. */
    @PostMapping("/{id}/retry")
    public IntakeResult.DeliverySummary retry(@PathVariable long id) {
        return service.retry(id);
    }
}
