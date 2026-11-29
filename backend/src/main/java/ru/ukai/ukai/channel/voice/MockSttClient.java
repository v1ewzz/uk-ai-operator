package ru.ukai.ukai.channel.voice;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Песочница STT: аудио принимается, но не распознаётся.
 * Реальное распознавание — [[SaluteSpeechStt]] при наличии ключей.
 */
@Component
@ConditionalOnProperty(name = "app.speech.provider", havingValue = "mock", matchIfMissing = true)
public class MockSttClient implements SttClient {

    @Override
    public String recognize(byte[] audio) {
        return null;
    }
}
