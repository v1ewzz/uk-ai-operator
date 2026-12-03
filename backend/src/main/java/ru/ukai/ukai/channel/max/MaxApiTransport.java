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
 * Реальный транспорт Bot API MAX (https://dev.max.ru).
 * Включается при MAX_MODE=api и MAX_BOT_TOKEN в .env: long polling /updates
 * + отправка сообщений POST /messages (ТЗ §3.1).
 */
@Component
@ConditionalOnProperty(name = "app.max.mode", havingValue = "api")
public class MaxApiTransport implements MaxTransport {

    private static final Logger log = LoggerFactory.getLogger(MaxApiTransport.class);
    private static final int SEND_ATTEMPTS = 3;

    private final AppProperties props;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final ObjectMapper mapper = new ObjectMapper();
    private volatile Long marker = null;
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
                // токен бота — в заголовке Authorization, а не в URL (URL попадает в логи и прокси)
                String url = props.max().apiBaseUrl() + "/updates?timeout=30&limit=100&types=message_created,bot_started"
                        + (marker != null ? "&marker=" + marker : "");
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("Authorization", props.max().apiToken())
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
        IncomingUpdate incoming = MaxUpdateParser.parse(update);
        if (incoming == null) {
            return;
        }
        try {
            handler.accept(incoming);
        } catch (Exception e) {
            // одно сломанное сообщение не должно останавливать цикл и повторяться бесконечно
            log.error("Ошибка обработки обновления MAX {}: {}", incoming.messageId(), e.getMessage(), e);
        }
    }

    /**
     * Отправка сообщения жителю. При временных сбоях (сеть, 429, 5xx) повторяет до трёх раз,
     * при окончательной неудаче БРОСАЕТ исключение — иначе уведомление о статусе было бы
     * помечено отправленным, хотя житель его не получил.
     */
    @Override
    public void sendMessage(String chatId, String text) {
        String url = props.max().apiBaseUrl() + "/messages?chat_id=" + chatId;
        Exception last = null;
        for (int attempt = 1; attempt <= SEND_ATTEMPTS; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("Authorization", props.max().apiToken())
                        .header("Content-Type", "application/json")
                        .timeout(Duration.ofSeconds(20))
                        .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(Map.of("text", text))))
                        .build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status < 300) {
                    return;
                }
                String body = response.body() == null ? "" : response.body().substring(0, Math.min(200, response.body().length()));
                last = new IllegalStateException("MAX sendMessage " + status + ": " + body);
                if (status != 429 && status < 500) {
                    break; // 4xx кроме 429 повторять бессмысленно
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Отправка в MAX прервана", e);
            } catch (Exception e) {
                last = e;
            }
            if (attempt < SEND_ATTEMPTS) {
                try {
                    Thread.sleep(1000L * attempt);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Отправка в MAX прервана", e);
                }
            }
        }
        log.error("Не удалось отправить сообщение в MAX chat {}: {}", chatId, last == null ? "" : last.getMessage());
        throw new IllegalStateException("Не удалось отправить сообщение в MAX: " + (last == null ? "" : last.getMessage()), last);
    }
}
