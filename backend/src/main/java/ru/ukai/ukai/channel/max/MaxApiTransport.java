package ru.ukai.ukai.channel.max;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ru.ukai.ukai.config.AppProperties;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Реальный транспорт Bot API MAX (https://dev.max.ru, platform-api2.max.ru).
 * Включается при MAX_MODE=api и MAX_BOT_TOKEN в .env: long polling /updates
 * + отправка сообщений POST /messages (ТЗ §3.1).
 */
@Component
@ConditionalOnProperty(name = "app.max.mode", havingValue = "api")
public class MaxApiTransport implements MaxTransport {

    private static final Logger log = LoggerFactory.getLogger(MaxApiTransport.class);

    private final AppProperties props;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final ObjectMapper mapper = new ObjectMapper();
    private volatile long marker = 0;
    private volatile boolean running;
    private Consumer<IncomingUpdate> handler;

    public MaxApiTransport(AppProperties props) {
        this.props = props;
    }

    public void start(Consumer<IncomingUpdate> updateHandler) {
        this.handler = updateHandler;
        this.running = true;
        Thread poller = Thread.ofPlatform().name("max-long-poll").daemon(true).start(this::pollLoop);
        log.info("Канал MAX запущен в режиме API (long polling)");
    }

    public void stop() {
        running = false;
    }

    private void pollLoop() {
        while (running) {
            try {
                String url = props.max().apiBaseUrl() + "/updates?access_token=" + props.max().apiToken()
                        + "&marker=" + marker + "&timeouts=30&version=0.0.1";
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(40))
                        .GET()
                        .build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    log.warn("MAX /updates ответил {}: {}", response.statusCode(),
                            response.body() == null ? "" : response.body().substring(0, Math.min(200, response.body().length())));
                    Thread.sleep(5000);
                    continue;
                }
                JsonNode root = mapper.readTree(response.body());
                for (JsonNode update : root.path("updates")) {
                    marker = update.path("marker").asLong(marker);
                    handleUpdateNode(update);
                }
                if (root.hasNonNull("marker")) {
                    marker = root.get("marker").asLong();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("Ошибка long polling MAX: {}", e.getMessage());
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private void handleUpdateNode(JsonNode update) {
        if (!"message_created".equals(update.path("update_type").asText())) {
            return;
        }
        JsonNode message = update.path("message");
        String text = message.path("body").path("text").asText(null);
        String chatId = message.path("recipient").path("chat_id").asText(null);
        if (text == null || chatId == null) {
            return;
        }
        JsonNode sender = message.path("sender");
        String name = (sender.path("first_name").asText("") + " "
                + sender.path("last_name").asText("")).trim();
        handler.accept(new IncomingUpdate(chatId, chatId, name, text));
    }

    @Override
    public void sendMessage(String chatId, String text) {
        try {
            String url = props.max().apiBaseUrl() + "/messages?access_token=" + props.max().apiToken()
                    + "&chat_id=" + chatId;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(Map.of("text", text))))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 300) {
                log.warn("MAX sendMessage {} : {} {}", chatId, response.statusCode(),
                        response.body() == null ? "" : response.body().substring(0, Math.min(200, response.body().length())));
            }
        } catch (Exception e) {
            log.error("Не удалось отправить сообщение в MAX chat {}: {}", chatId, e.getMessage());
        }
    }
}
