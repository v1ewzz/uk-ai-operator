package ru.ukai.ukai.channel.max;

/** Входящее сообщение жителя из канала MAX. */
public record IncomingUpdate(String chatId, String contact, String senderName, String text) {
}
