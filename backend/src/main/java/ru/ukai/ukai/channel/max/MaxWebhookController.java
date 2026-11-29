package ru.ukai.ukai.channel.max;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhook Bot API MAX (режим api): платформа присылает обновления
 * на публичный адрес. Обработчик не требует сессии админа.
 */
@RestController
@RequestMapping("/api/v1/max")
@ConditionalOnProperty(name = "app.max.mode", havingValue = "api")
public class MaxWebhookController {

    private static final Logger log = LoggerFactory.getLogger(MaxWebhookController.class);

    private final MaxBotService bot;
    private final ObjectMapper mapper = new ObjectMapper();

    public MaxWebhookController(MaxBotService bot) {
        this.bot = bot;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(@RequestBody String payload) {
        try {
            JsonNode root = mapper.readTree(payload);
            for (JsonNode update : root.path("updates")) {
                String updateType = update.path("update_type").asText();
                JsonNode message = update.path("message");
                String text = message.path("body").path("text").asText(null);
                String chatId = message.path("recipient").path("chat_id").asText(null);
                if ("message_created".equals(updateType) && text != null && chatId != null) {
                    JsonNode sender = message.path("sender");
                    String name = (sender.path("first_name").asText("") + " "
                            + sender.path("last_name").asText("")).trim();
                    bot.handleUpdate(new IncomingUpdate(chatId, chatId, name, text));
                }
            }
        } catch (Exception e) {
            log.warn("Не удалось разобрать webhook MAX: {}", e.getMessage());
        }
        // платформа ждёт 200 даже при частичных ошибках, иначе повторит endlessly
        return ResponseEntity.ok().build();
    }
}
