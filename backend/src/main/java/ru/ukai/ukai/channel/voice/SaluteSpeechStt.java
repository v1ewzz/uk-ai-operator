package ru.ukai.ukai.channel.voice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ru.ukai.ukai.config.AppProperties;
import ru.ukai.ukai.llm.LlmHttp;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * SaluteSpeech STT: POST /rest/v1/speech:recognize (ТЗ §4.3).
 * Браузер шлёт аудио-чанки целиком после паузы (audio_end).
 */
@Component
@ConditionalOnProperty(name = "app.speech.provider", havingValue = "salutespeech")
public class SaluteSpeechStt implements SttClient {

    private static final Logger log = LoggerFactory.getLogger(SaluteSpeechStt.class);

    private final AppProperties props;
    private final SaluteSpeechAuth auth;
    private final ObjectMapper mapper = new ObjectMapper();

    public SaluteSpeechStt(AppProperties props, SaluteSpeechAuth auth) {
        this.props = props;
        this.auth = auth;
    }

    @Override
    public String recognize(byte[] audio) {
        try {
            AppProperties.Speech.Salutespeech cfg = props.speech().salutespeech();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.baseUrl() + "/rest/v1/speech:recognize"))
                    .header("Authorization", "Bearer " + auth.token())
                    .header("Content-Type", "audio/wav")
                    .timeout(Duration.ofSeconds(40))
                    .POST(HttpRequest.BodyPublishers.ofByteArray(audio))
                    .build();
            HttpResponse<String> response = LlmHttp.client(cfg.verifySsl())
                    .send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("SaluteSpeech STT {}: {}", response.statusCode(),
                        response.body() == null ? "" : response.body().substring(0, Math.min(200, response.body().length())));
                return null;
            }
            JsonNode root = mapper.readTree(response.body());
            return root.path("result").path("texts").path(0).path("text").asText(null);
        } catch (Exception e) {
            log.warn("SaluteSpeech STT ошибка: {}", e.getMessage());
            return null;
        }
    }
}
