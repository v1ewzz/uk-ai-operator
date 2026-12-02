package ru.ukai.ukai.channel.max;

/**
 * Входящее сообщение жителя из канала MAX.
 *
 * @param messageId идентификатор сообщения в MAX (mid) для защиты от повторной доставки; может быть null
 */
public record IncomingUpdate(String chatId, String contact, String senderName, String text, String messageId) {

    /** Для симулятора и тестов: без идентификатора сообщения. */
    public IncomingUpdate(String chatId, String contact, String senderName, String text) {
        this(chatId, contact, senderName, text, null);
    }
}
