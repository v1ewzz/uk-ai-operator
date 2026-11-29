package ru.ukai.ukai.channel.max;

/** Транспорт канала MAX: доставка сообщений жителю (ТЗ §3). */
public interface MaxTransport {

    void sendMessage(String chatId, String text);
}
