package ru.ukai.ukai.channel.voice;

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
 * SaluteSpeech TTS: POST /rest/v1/speech:synthesize, голос May (ТЗ §4.6).
 */
@Component
@ConditionalOnProperty(name = "app.speech.provider", havingValue = "salutespeech")
public class SaluteSpeechTts implements TtsClient {

    private static final Logger log = LoggerFactory.getLogger(SaluteSpeechTts.class);

    private final AppProperties props;
    private final SaluteSpeechAuth auth;

    public SaluteSpeechTts(AppProperties props, SaluteSpeechAuth auth) {
        this.props = props;
        this.auth = auth;
    }

    @Override
    public byte[] synthesize(String text) {
        try {
            AppProperties.Speech.Salutespeech cfg = props.speech().salutespeech();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.baseUrl() + "/rest/v1/speech:synthesize?format=wav16k&voice=May"))
                    .header("Authorization", "Bearer " + auth.token())
                    .header("Content-Type", "text/plain")
                    .timeout(Duration.ofSeconds(40))
                    .POST(HttpRequest.BodyPublishers.ofString(text))
                    .build();
            HttpResponse<byte[]> response = LlmHttp.client(cfg.verifySsl())
                    .send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                log.warn("SaluteSpeech TTS {}: {} байт", response.statusCode(),
                        response.body() == null ? 0 : response.body().length);
                return null;
            }
            return response.body();
        } catch (Exception e) {
            log.warn("SaluteSpeech TTS ошибка: {}", e.getMessage());
            return null;
        }
    }
}
