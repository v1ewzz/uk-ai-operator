package ru.ukai.ukai.intake;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.ukai.ukai.common.CanonicalRequest;
import ru.ukai.ukai.common.PagedResult;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** API приёма заявок и журнала для диспетчера. */
@RestController
@RequestMapping("/api/v1/requests")
public class RequestController {

    private final RequestIntakeService intake;
    private final RequestStatusService statuses;
    private final RequestRepository requests;
    private final ObjectMapper objectMapper;

    public RequestController(RequestIntakeService intake, RequestStatusService statuses,
                             RequestRepository requests, ObjectMapper objectMapper) {
        this.intake = intake;
        this.statuses = statuses;
        this.requests = requests;
        this.objectMapper = objectMapper;
    }

    /** Единая точка входа канонического формата от обоих каналов (ТЗ §2). */
    @PostMapping
    public IntakeResult submit(@RequestBody CanonicalRequest request) {
        return intake.submit(request);
    }

    @GetMapping
    public PagedResult<RequestResponse> list(
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        RequestRepository.RequestFilter filter = new RequestRepository.RequestFilter(
                source, status, category, q,
                from != null ? from.atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime() : null,
                to != null ? to.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime() : null,
                Math.max(0, page), Math.min(Math.max(1, size), 100));
        List<RequestResponse> items = requests.search(filter).stream()
                .map(this::toResponse).toList();
        long total = requests.count(filter);
        return new PagedResult<>(items, total, filter.page(), filter.size());
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable UUID id) {
        RequestRow row = requests.findById(id)
                .orElseThrow(() -> new ru.ukai.ukai.common.NotFoundException("Заявка не найдена: " + id));
        return Map.of(
                "request", toResponse(row),
                "history", requests.history(id));
    }

    public record StatusUpdate(String status, String comment, String actor, String assignee) {
    }

    @PatchMapping("/{id}/status")
    public RequestResponse changeStatus(@PathVariable UUID id, @RequestBody StatusUpdate update) {
        RequestRow row = statuses.changeStatus(id, update.status(), update.comment(),
                update.actor(), update.assignee());
        return toResponse(row);
    }

    RequestResponse toResponse(RequestRow row) {
        Map<String, Object> metadata = null;
        if (row.getMetadata() != null && !row.getMetadata().isBlank()) {
            try {
                metadata = objectMapper.readValue(row.getMetadata(),
                        new TypeReference<Map<String, Object>>() {
                        });
            } catch (Exception ignored) {
                metadata = Map.of();
            }
        }
        return new RequestResponse(
                row.getId() != null ? row.getId().toString() : null,
                row.getSeq(),
                row.getSource(),
                row.getStatus(),
                row.getPriority(),
                row.getCategory(),
                row.getDescription(),
                new RequestResponse.Resident(row.getResidentName(), row.getResidentPhone(), row.getResidentContact()),
                new RequestResponse.Property(row.getAddress(), row.getApartment()),
                row.getTranscript(),
                metadata,
                row.getAssignee(),
                row.getCreatedAt(),
                row.getUpdatedAt());
    }
}
