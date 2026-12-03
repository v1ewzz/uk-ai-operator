package ru.ukai.ukai.channel.voice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ru.ukai.ukai.config.AppProperties;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

/**
 * Распознавание речи через Whisper large-v3-turbo на Groq.
 *
 * <p>Использует OpenAI-совместимый endpoint {@code POST /audio/transcriptions}.
 * Браузерный MediaRecorder отдаёт WebM/Opus — Groq принимает webm напрямую,
 * поэтому отдельная конвертация в WAV не нужна. Ответ — текст фразы жителя.
 *
 * <p>Включается через {@code SPEECH_PROVIDER=groq}. Это только STT: TTS остаётся
 * моком, ответ оператора показывается текстом (субтитрами).
 */
@Component
@ConditionalOnProperty(name = "app.speech.provider", havingValue = "groq")
public class GroqStt implements SttClient {

    private static final Logger log = LoggerFactory.getLogger(GroqStt.class);

    private final AppProperties props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public GroqStt(AppProperties props) {
        this.props = props;
    }

    @Override
    public String recognize(byte[] audio) {
        if (audio == null || audio.length == 0) {
            return null;
        }
        AppProperties.Speech.Groq cfg = props.speech().groq();
        if (cfg == null || cfg.apiKey() == null || cfg.apiKey().isBlank()) {
            log.warn("Groq STT запрошен, но GROQ_API_KEY не задан");
            return null;
        }
        try {
            String boundary = "----GroqBoundary" + UUID.randomUUID().toString().replace("-", "");
            ByteArrayOutputStream body = new ByteArrayOutputStream(audio.length + 512);
            writeField(body, boundary, "model", cfg.model());
            if (cfg.language() != null && !cfg.language().isBlank()) {
                writeField(body, boundary, "language", cfg.language());
            }
            writeAscii(body, "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"audio.webm\"\r\n"
                    + "Content-Type: audio/webm\r\n\r\n");
            body.write(audio);
            writeAscii(body, "\r\n--" + boundary + "--\r\n");

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.baseUrl() + "/audio/transcriptions"))
                    .header("Authorization", "Bearer " + cfg.apiKey())
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .timeout(Duration.ofSeconds(60))
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                    .build();

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                String error = response.body() == null ? ""
                        : response.body().substring(0, Math.min(300, response.body().length()));
                log.warn("Groq STT {}: {}", response.statusCode(), error);
                return null;
            }
            JsonNode root = mapper.readTree(response.body());
            String text = root.path("text").asText(null);
            return text == null || text.isBlank() ? null : text.trim();
        } catch (Exception e) {
            // ключ и текст жителя в лог не попадают
            log.warn("Groq STT ошибка: {}", e.getMessage());
            return null;
        }
    }

    private static void writeField(ByteArrayOutputStream out, String boundary, String name, String value) throws Exception {
        writeAscii(out, "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n");
    }

    private static void writeAscii(ByteArrayOutputStream out, String value) throws Exception {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.write(bytes, 0, bytes.length);
    }
}
