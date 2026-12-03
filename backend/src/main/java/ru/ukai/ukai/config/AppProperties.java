package ru.ukai.ukai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки приложения: режим песочницы, доступы к внешним сервисам.
 * Все ключи приходят из .env (см. .env.example), в коде не хранятся (ТЗ §8).
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String mode,
        Admin admin,
        Excel excel,
        Max max,
        Llm llm,
        Speech speech
) {

    public boolean sandbox() {
        return "sandbox".equalsIgnoreCase(mode);
    }

    public record Admin(String username, String password) {
    }

    public record Excel(String outputDir, boolean demoErrorOnFirstAttempt) {
    }

    public record Max(String mode, String apiBaseUrl, String apiToken, long pollIntervalMs) {
    }

    public record Llm(String provider, Gigachat gigachat, Yandexgpt yandexgpt) {
        public record Gigachat(String apiKey, String baseUrl, String authUrl, String model, boolean verifySsl) {
        }

        public record Yandexgpt(String iamToken, String folderId, String model, String baseUrl, boolean verifySsl) {
        }
    }

    public record Speech(String provider, Salutespeech salutespeech, Groq groq) {
        public record Salutespeech(String apiKey, String authUrl, String baseUrl, boolean verifySsl) {
        }

        /** Whisper через Groq: OpenAI-совместимый endpoint /audio/transcriptions. */
        public record Groq(String apiKey, String baseUrl, String model, String language) {
        }
    }
}
