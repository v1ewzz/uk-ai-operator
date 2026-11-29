package ru.ukai.ukai.channel.voice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import ru.ukai.ukai.dialog.BotReply;
import ru.ukai.ukai.dialog.DialogEngine;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Голосовой канал (ТЗ §4): браузерный звонок — микрофон жителя
 * передаётся по WebSocket, сервер распознаёт (STT), ведёт диалог
 * через общий автомат и отвечает текстом/аудио (TTS).
 * Клиентские сообщения: start | text | audio_end | end.
 */
@Component
public class VoiceWebSocketHandler extends AbstractWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(VoiceWebSocketHandler.class);
    private static final int MAX_AUDIO_BYTES = 8 * 1024 * 1024;

    private final ObjectMapper mapper;
    private final DialogEngine dialogEngine;
    private final ObjectProvider<SttClient> stt;
    private final ObjectProvider<TtsClient> tts;
    private final Map<String, Call> calls = new ConcurrentHashMap<>();

    private static class Call {
        String callId;
        String contact;
        String name;
        final ByteArrayOutputStream audio = new ByteArrayOutputStream();
    }

    public VoiceWebSocketHandler(ObjectMapper mapper, DialogEngine dialogEngine,
                                 ObjectProvider<SttClient> stt, ObjectProvider<TtsClient> tts) {
        this.mapper = mapper;
        this.dialogEngine = dialogEngine;
        this.stt = stt;
        this.tts = tts;
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            JsonNode json = mapper.readTree(message.getPayload());
            String type = json.path("type").asText("");
            switch (type) {
                case "start" -> startCall(session, json);
                case "text" -> {
                    Call call = calls.get(session.getId());
                    if (call == null) {
                        send(session, Map.of("type", "notice", "text", "Сначала начните звонок"));
                        return;
                    }
                    handleUtterance(session, call, json.path("text").asText(""));
                }
                case "audio_end" -> finishAudio(session);
                case "end" -> {
                    calls.remove(session.getId());
                    send(session, Map.of("type", "call_ended"));
                }
                default -> send(session, Map.of("type", "notice", "text", "Неизвестная команда"));
            }
        } catch (Exception e) {
            log.error("Ошибка WebSocket голосового канала: {}", e.getMessage(), e);
            trySend(session, Map.of("type", "notice", "text", "Техническая ошибка, повторите"));
        }
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        Call call = calls.get(session.getId());
        if (call == null) {
            return;
        }
        byte[] payload = message.getPayload().array();
        synchronized (call.audio) {
            if (call.audio.size() + payload.length <= MAX_AUDIO_BYTES) {
                call.audio.writeBytes(payload);
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        calls.remove(session.getId());
    }

    private void startCall(WebSocketSession session, JsonNode json) throws Exception {
        Call call = new Call();
        call.callId = UUID.randomUUID().toString();
        call.contact = json.hasNonNull("phone") && !json.path("phone").asText().isBlank()
                ? json.get("phone").asText()
                : "call:" + call.callId;
        call.name = json.hasNonNull("name") ? json.get("name").asText() : null;
        calls.put(session.getId(), call);
        send(session, Map.of("type", "call_started", "call_id", call.callId,
                "mode", stt.getIfAvailable() != null ? stt.getIfAvailable().getClass().getSimpleName() : "mock"));
        // живое приветствие сразу после соединения — как у настоящего оператора
        send(session, Map.of("type", "bot", "text",
                "Здравствуйте! Вы дозвонились до управляющей компании. Слушаю вас."));
    }

    /** Плохое качество связи и неразборчивая речь (ТЗ §4.10): STT вернул null. */
    private void finishAudio(WebSocketSession session) throws Exception {
        Call call = calls.get(session.getId());
        if (call == null) {
            return;
        }
        byte[] audio;
        synchronized (call.audio) {
            audio = call.audio.toByteArray();
            call.audio.reset();
        }
        SttClient sttClient = stt.getIfAvailable();
        if (sttClient == null || audio.length == 0) {
            send(session, Map.of("type", "notice",
                    "text", "Речь не распознана. Введите текст или повторите аудио."));
            return;
        }
        String recognized = sttClient.recognize(audio);
        if (recognized == null || recognized.isBlank()) {
            send(session, Map.of("type", "notice",
                    "text", "Речь не распознана. Введите текст или повторите аудио."));
            return;
        }
        handleUtterance(session, call, recognized);
    }

    private void handleUtterance(WebSocketSession session, Call call, String text) throws Exception {
        BotReply reply = dialogEngine.handle("phone", ru.ukai.ukai.dialog.SessionIds.forVoice(call.callId),
                call.contact, call.name, text);
        send(session, Map.of("type", "bot", "text", reply.text()));
        if (reply.requestCreated()) {
            send(session, Map.of("type", "request_created",
                    "request_id", String.valueOf(reply.requestId()),
                    "number", reply.requestNumber()));
        }
        TtsClient ttsClient = tts.getIfAvailable();
        if (ttsClient != null && reply.text() != null) {
            byte[] audio = ttsClient.synthesize(reply.text());
            if (audio != null && audio.length > 0) {
                send(session, Map.of("type", "audio",
                        "data", Base64.getEncoder().encodeToString(audio)));
            }
        }
    }

    private void send(WebSocketSession session, Map<String, Object> payload) throws Exception {
        String json = mapper.writeValueAsString(payload);
        synchronized (session) {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(json));
            }
        }
    }

    private void trySend(WebSocketSession session, Map<String, Object> payload) {
        try {
            send(session, payload);
        } catch (Exception ignored) {
            // сессия уже закрыта
        }
    }
}
