package ru.ukai.ukai.llm;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.ukai.ukai.config.AppProperties;

/** Выбор провайдера языковой модели по настройкам (mock | gigachat | yandexgpt). */
@Configuration
public class LlmConfig {

    @Bean
    @org.springframework.context.annotation.Primary
    public LlmClient llmClient(AppProperties props, MockLlmClient mock,
                               GigaChatClient gigachat, YandexGptClient yandexgpt) {
        return switch (props.llm().provider() == null ? "mock" : props.llm().provider()) {
            case "gigachat" -> gigachat;
            case "yandexgpt" -> yandexgpt;
            default -> mock;
        };
    }
}
