package ru.ukai.ukai.channel.max;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.ukai.ukai.config.AppProperties;
import ru.ukai.ukai.dialog.SessionRepository;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Dev-инструмент: симулятор чата MAX без токена бота.
 * Вспомогательная страница для проверки сквозного сценария (ТЗ §1),
 * не самостоятельный продукт.
 */
@RestController
@RequestMapping("/api/v1/dev/max")
@ConditionalOnProperty(name = "app.max.mode", havingValue = "mock", matchIfMissing = true)
public class MaxSimulatorController {

    private final MockMaxTransport transport;
    private final SessionRepository sessions;
    private final AppProperties props;

    public MaxSimulatorController(MockMaxTransport transport, SessionRepository sessions,
                                  AppProperties props) {
        this.transport = transport;
        this.sessions = sessions;
        this.props = props;
    }

    public record SimulateRequest(@com.fasterxml.jackson.annotation.JsonProperty("chatId") String chatId,
                                  String text, String name) {
    }

    @PostMapping("/simulate")
    public Map<String, Object> simulate(@RequestBody SimulateRequest request) {
        String chatId = request.chatId() == null || request.chatId().isBlank()
                ? String.valueOf(100000 + Math.abs(UUID.randomUUID().hashCode()) % 899999)
                : request.chatId();
        String name = request.name() == null || request.name().isBlank() ? "Житель" : request.name();
        transport.dispatch(new IncomingUpdate(chatId, chatId, name, request.text()));
        return Map.of("chatId", chatId, "messages", transport.messages(chatId));
    }

    @GetMapping("/messages")
    public Map<String, Object> messages(@RequestParam String chatId) {
        return Map.of("chatId", chatId, "messages", transport.messages(chatId));
    }

    @PostMapping("/reset")
    public Map<String, Object> reset(@RequestBody Map<String, String> body) {
        String chatId = body.getOrDefault("chatId", "");
        sessions.delete(ru.ukai.ukai.dialog.SessionIds.forMax(chatId));
        transport.clear(chatId);
        return Map.of("ok", true);
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of(
                "mode", props.max().mode(),
                "configured", props.max().apiToken() != null && !props.max().apiToken().isBlank(),
                "checkedAt", OffsetDateTime.now());
    }
}
