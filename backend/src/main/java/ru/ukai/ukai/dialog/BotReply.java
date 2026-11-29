package ru.ukai.ukai.dialog;

import java.util.UUID;

/** Ответ оператора жителю: текст и, если заявка создана, её реквизиты. */
public record BotReply(String text, UUID requestId, Long requestNumber, boolean requestCreated) {
}
