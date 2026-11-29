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
import java.util.UUID;

/** OAuth SaluteSpeech (Сбер): общий доступ по ключу SALUTE_API_KEY. */
@Component
@ConditionalOnProperty(name = "app.speech.provider", havingValue = "salutespeech")
public class SaluteSpeechAuth {

    private static final Logger log = LoggerFactory.getLogger(SaluteSpeechAuth.class);

    private final AppProperties props;
    private final ObjectMapper mapper = new ObjectMapper();
    private volatile String accessToken;
    private volatile long tokenExpiresAt;

    public SaluteSpeechAuth(AppProperties props) {
        this.props = props;
    }

    public synchronized String token() throws Exception {
        long now = System.currentTimeMillis();
        if (accessToken != null && now < tokenExpiresAt) {
            return accessToken;
        }
        AppProperties.Speech.Salutespeech cfg = props.speech().salutespeech();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(cfg.authUrl() + "/api/v2/oauth"))
                .header("Authorization", "Basic " + cfg.apiKey())
                .header("RqUID", UUID.randomUUID().toString())
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(20))
                .POST(HttpRequest.BodyPublishers.ofString("{\"scope\":\"SALUTE_SPEECH_PERS\"}"))
                .build();
        HttpResponse<String> response = LlmHttp.client(cfg.verifySsl())
                .send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("SaluteSpeech OAuth " + response.statusCode());
        }
        JsonNode root = mapper.readTree(response.body());
        accessToken = root.path("access_token").asText();
        tokenExpiresAt = now + 20 * 60 * 1000L;
        log.debug("SaluteSpeech токен обновлён");
        return accessToken;
    }
}
