package ru.ukai.ukai.channel.max;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ru.ukai.ukai.config.AppProperties;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Песочница MAX: сообщения не уходят в сеть, а попадают в журнал чата,
 * который показывает симулятор в UI. Позволяет проверить полный сценарий
 * без токена бота (ТЗ §3.1 — изучение MAX API идёт до подключения).
 */
@Component
@ConditionalOnProperty(name = "app.max.mode", havingValue = "mock", matchIfMissing = true)
public class MockMaxTransport implements MaxTransport {

    public record ChatMessage(String direction, String text, OffsetDateTime at) {
    }

    private final Map<String, List<ChatMessage>> chats = new ConcurrentHashMap<>();
    private Consumer<IncomingUpdate> handler;

    public MockMaxTransport(AppProperties props) {
        // props используется только для логирования конфигурации при старте
    }

    public void setHandler(Consumer<IncomingUpdate> handler) {
        this.handler = handler;
    }

    /** Симулятор UI вызывает это вместо реального сообщения от жителя. */
    public void dispatch(IncomingUpdate update) {
        chats.computeIfAbsent(update.chatId(), k -> new CopyOnWriteArrayList<>())
                .add(new ChatMessage("in", update.text(), OffsetDateTime.now()));
        if (handler != null) {
            handler.accept(update);
        }
    }

    public List<ChatMessage> messages(String chatId) {
        return List.copyOf(chats.getOrDefault(chatId, new ArrayList<>()));
    }

    public void clear(String chatId) {
        chats.remove(chatId);
    }

    @Override
    public void sendMessage(String chatId, String text) {
        chats.computeIfAbsent(chatId, k -> new CopyOnWriteArrayList<>())
                .add(new ChatMessage("out", text, OffsetDateTime.now()));
    }
}
