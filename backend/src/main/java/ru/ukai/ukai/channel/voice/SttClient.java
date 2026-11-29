package ru.ukai.ukai.channel.voice;

/**
 * Speech-to-Text (ТЗ §4.3): речь жителя → текст.
 * В песочнице возвращается null — страница звонка просит текст.
 */
public interface SttClient {

    String recognize(byte[] audio);
}
