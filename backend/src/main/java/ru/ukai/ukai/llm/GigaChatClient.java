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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * GigaChat (Сбер) — реальный провайдер LLM. Включается при
 * LLM_PROVIDER=gigachat и GIGACHAT_API_KEY в .env (ТЗ §9.7).
 */
@Component
public class GigaChatClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(GigaChatClient.class);
    private static final String SYSTEM_PROMPT = EXTRACTION_PROMPT;

    private final AppProperties props;
    private final ObjectMapper mapper = new ObjectMapper();
    private volatile String accessToken;
    private volatile long tokenExpiresAt;

    public GigaChatClient(AppProperties props) {
        this.props = props;
    }

    @Override
    public LlmAnalysis analyze(String userText, DialogSlots currentSlots, String phase) {
        try {
            String content = chat(userText);
            return parse(content);
        } catch (Exception e) {
            log.warn("GigaChat недоступен, отвечаю по правилам песочницы: {}", e.getMessage());
            return new LlmAnalysis("request", Map.of(), null);
        }
    }

    String chat(String userText) throws Exception {
        String token = token();
        Map<String, Object> body = Map.of(
                "model", props.llm().gigachat().model(),
                "temperature", 0.1,
                "messages", List.of(
                        Map.of("role", "system", "content", SYSTEM_PROMPT),
                        Map.of("role", "user", "content", userText)));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(props.llm().gigachat().baseUrl() + "/v1/chat/completions"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                .build();
        HttpResponse<String> response = LlmHttp.client(props.llm().gigachat().verifySsl())
                .send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 401) {
            accessToken = null;
            token = token();
            HttpRequest retry = HttpRequest.newBuilder(request.uri())
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(30))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            response = LlmHttp.client(props.llm().gigachat().verifySsl())
                    .send(retry, HttpResponse.BodyHandlers.ofString());
        }
        JsonNode root = mapper.readTree(response.body());
        return root.path("choices").path(0).path("message").path("content").asText();
    }

    private synchronized String token() throws Exception {
        long now = System.currentTimeMillis();
        if (accessToken != null && now < tokenExpiresAt) {
            return accessToken;
        }
        AppProperties.Llm.Gigachat cfg = props.llm().gigachat();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(cfg.authUrl() + "/api/v2/oauth"))
                .header("Authorization", "Basic " + cfg.apiKey())
                .header("RqUID", UUID.randomUUID().toString())
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(20))
                .POST(HttpRequest.BodyPublishers.ofString("{\"scope\":\"GIGACHAT_API_PERS\"}"))
                .build();
        HttpResponse<String> response = LlmHttp.client(cfg.verifySsl())
                .send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("GigaChat OAuth " + response.statusCode());
        }
        JsonNode root = mapper.readTree(response.body());
        accessToken = root.path("access_token").asText();
        tokenExpiresAt = now + 25 * 60 * 1000L;
        return accessToken;
    }

    private LlmAnalysis parse(String content) throws Exception {
        String json = content.trim()
                .replaceFirst("^```(json)?", "")
                .replaceFirst("```$", "")
                .trim();
        JsonNode root = mapper.readTree(json);
        Map<String, String> slots = new HashMap<>();
        JsonNode slotsNode = root.path("slots");
        slotsNode.fieldNames().forEachRemaining(name ->
                slots.put(name, slotsNode.path(name).asText()));
        return new LlmAnalysis(root.path("intent").asText("request"), slots,
                root.hasNonNull("category") ? root.get("category").asText() : null);
    }
}
