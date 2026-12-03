package ru.ukai.ukai.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import ru.ukai.ukai.config.AppProperties;
import ru.ukai.ukai.dialog.DialogSlots;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * YandexGPT Lite — реальный провайдер LLM (≈0,70 ₽/мин по аналитике).
 * Включается при LLM_PROVIDER=yandexgpt, ключи YANDEXGPT_IAM_TOKEN
 * и YANDEXGPT_FOLDER_ID в .env.
 */
@Component
public class YandexGptClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(YandexGptClient.class);
    private static final String SYSTEM_PROMPT = EXTRACTION_PROMPT;

    private final AppProperties props;
    private final ObjectMapper mapper = new ObjectMapper();

    public YandexGptClient(AppProperties props) {
        this.props = props;
    }

    @Override
    public LlmAnalysis analyze(String userText, DialogSlots currentSlots, String phase) {
        try {
            AppProperties.Llm.Yandexgpt cfg = props.llm().yandexgpt();
            String modelUri = "gpt://" + cfg.folderId() + "/" + cfg.model();
            Map<String, Object> body = Map.of(
                    "modelUri", modelUri,
                    "completionOptions", Map.of("stream", false, "temperature", 0.1, "maxTokens", "400"),
                    "messages", List.of(
                            Map.of("role", "system", "text", SYSTEM_PROMPT),
                            Map.of("role", "user", "text", userText)));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(cfg.baseUrl() + "/foundationModels/v1/completion"))
                    .header("Authorization", "Bearer " + cfg.iamToken())
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(30))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = LlmHttp.client(cfg.verifySsl())
                    .send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("YandexGPT " + response.statusCode());
            }
            JsonNode root = mapper.readTree(response.body());
            String content = root.path("result").path("alternatives").path(0)
                    .path("message").path("text").asText();
            return LlmResponseParser.parse(mapper, content);
        } catch (Exception e) {
            log.warn("YandexGPT недоступен, отвечаю по правилам песочницы: {}", e.getMessage());
            return new LlmAnalysis("request", Map.of(), null);
        }
    }
}
