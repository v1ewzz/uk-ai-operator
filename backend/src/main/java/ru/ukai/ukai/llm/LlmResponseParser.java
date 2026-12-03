package ru.ukai.ukai.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;

/** Разбор JSON-ответа модели; общий для GigaChat и YandexGPT. */
final class LlmResponseParser {

    private LlmResponseParser() {
    }

    static LlmClient.LlmAnalysis parse(ObjectMapper mapper, String content) throws Exception {
        if (content == null) {
            throw new IllegalStateException("Пустой ответ модели");
        }
        // модель может обернуть JSON в ```json … ``` или добавить пояснение вокруг
        int from = content.indexOf('{');
        int to = content.lastIndexOf('}');
        if (from < 0 || to <= from) {
            throw new IllegalStateException("В ответе модели нет JSON");
        }
        JsonNode root = mapper.readTree(content.substring(from, to + 1));
        Map<String, String> slots = new HashMap<>();
        JsonNode slotsNode = root.path("slots");
        slotsNode.fieldNames().forEachRemaining(name -> {
            JsonNode v = slotsNode.path(name);
            // JSON null раньше превращался в строку "null" через asText()
            if (v.isValueNode() && !v.isNull()) {
                slots.put(name, v.asText());
            }
        });
        String intent = root.hasNonNull("intent") ? root.get("intent").asText() : "request";
        String category = root.hasNonNull("category") ? root.get("category").asText() : null;
        return new LlmClient.LlmAnalysis(intent, slots, category);
    }
}
