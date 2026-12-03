package ru.ukai.ukai.channel.max;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Webhook Bot API MAX (режим api): платформа присылает обновления на публичный адрес.
 * Эндпоинт открыт без сессии админа, поэтому запрос обязан содержать секрет подписки
 * (заголовок X-Max-Bot-Api-Secret, значение MAX_WEBHOOK_SECRET). Без настроенного секрета
 * все запросы отклоняются — иначе любой мог бы создавать заявки от имени «жителей».
 */
@RestController
@RequestMapping("/api/v1/max")
@ConditionalOnProperty(name = "app.max.mode", havingValue = "api")
public class MaxWebhookController {

    private static final Logger log = LoggerFactory.getLogger(MaxWebhookController.class);

    private final MaxBotService bot;
    private final String webhookSecret;
    private final ObjectMapper mapper = new ObjectMapper();

    public MaxWebhookController(MaxBotService bot,
                                @Value("${app.max.webhook-secret:}") String webhookSecret) {
        this.bot = bot;
        this.webhookSecret = webhookSecret == null ? "" : webhookSecret;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(@RequestBody String payload,
                                        @RequestHeader(value = "X-Max-Bot-Api-Secret", required = false) String secret) {
        if (webhookSecret.isBlank()) {
            log.warn("Webhook MAX отклонён: MAX_WEBHOOK_SECRET не задан");
            return ResponseEntity.status(503).build();
        }
        if (secret == null || !MessageDigest.isEqual(
                secret.getBytes(StandardCharsets.UTF_8), webhookSecret.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(401).build();
        }
        try {
            JsonNode root = mapper.readTree(payload);
            // платформа присылает один update; на случай пакета поддерживаем и {"updates": [...]}
            if (root.has("updates")) {
                for (JsonNode update : root.path("updates")) {
                    dispatch(update);
                }
            } else {
                dispatch(root);
            }
        } catch (Exception e) {
            log.warn("Не удалось разобрать webhook MAX: {}", e.getMessage());
        }
        // платформа ждёт 200 даже при ошибке разбора, иначе будет бесконечно повторять
        return ResponseEntity.ok().build();
    }

    private void dispatch(JsonNode update) {
        IncomingUpdate incoming = MaxUpdateParser.parse(update);
        if (incoming != null) {
            bot.handleUpdate(incoming);
        }
    }
}
