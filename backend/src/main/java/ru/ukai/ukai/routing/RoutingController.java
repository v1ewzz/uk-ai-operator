package ru.ukai.ukai.routing;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/routing")
public class RoutingController {

    private final RoutingService service;

    public RoutingController(RoutingService service) {
        this.service = service;
    }

    public record RoutingUpdate(String source, String destination, boolean enabled,
                                Map<String, Object> fieldMapping) {
    }

    @GetMapping
    public List<RoutingRuleRow> rules() {
        return service.listRules();
    }

    @PutMapping
    public RoutingRuleRow update(@RequestBody RoutingUpdate update) {
        return service.update(update.source(), update.destination(), update.enabled(), update.fieldMapping());
    }
}
