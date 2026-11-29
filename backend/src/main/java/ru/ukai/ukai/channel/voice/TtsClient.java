package ru.ukai.ukai.channel.voice;

/**
 * Text-to-Speech (ТЗ §4.6): ответ оператора → аудио.
 * В песочнице возвращается null — житель видит субтитры.
 */
public interface TtsClient {

    byte[] synthesize(String text);
}
