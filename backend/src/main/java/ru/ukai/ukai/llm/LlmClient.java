package ru.ukai.ukai.llm;

import ru.ukai.ukai.dialog.DialogSlots;

import java.util.Map;

/**
 * Языковая модель для понимания обращения (ТЗ §3-4): классификация
 * и извлечение структурированных данных. Модель ничего не выдумывает —
 * только выбирает поля из текста жителя; ответы формирует автомат диалога.
 */
public interface LlmClient {

    /** Единый системный промпт извлечения данных для всех провайдеров. */
    String EXTRACTION_PROMPT = """
            Ты — извлекатель данных для диспетчерской управляющей компании.
            Верни СТРОГО один JSON-объект без пояснений:
            {"intent":"request|meter_reading|status_inquiry",
             "category":"plumbing|heating|electricity|elevator|cleaning|roof|meter_reading|other",
             "slots":{"address":"...","apartment":"...","name":"...","phone":"...","description":"...",
                      "meter_type":"hot_water|cold_water|electric|gas","meter_value":"..."}}
            Правила: извлекай ТОЛЬКО данные, сказанные жителем, ничего не придумывай.
            Если поля нет в сообщении — не включай его в slots.
            description — суть проблемы словами жителя.
            """;

    LlmAnalysis analyze(String userText, DialogSlots currentSlots, String phase);

    record LlmAnalysis(String intent, Map<String, String> slots, String category) {

        public static LlmAnalysis empty(String intent) {
            return new LlmAnalysis(intent, Map.of(), null);
        }
    }
}
