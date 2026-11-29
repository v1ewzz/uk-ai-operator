package ru.ukai.ukai.channel.voice;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Песочница TTS: озвучки нет, жителю показываются субтитры.
 * Реальный синтез — [[SaluteSpeechTts]] при наличии ключей.
 */
@Component
@ConditionalOnProperty(name = "app.speech.provider", havingValue = "mock", matchIfMissing = true)
public class MockTtsClient implements TtsClient {

    @Override
    public byte[] synthesize(String text) {
        return null;
    }
}
