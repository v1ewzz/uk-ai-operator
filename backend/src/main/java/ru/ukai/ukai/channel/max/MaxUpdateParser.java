package ru.ukai.ukai.channel.max;

import com.fasterxml.jackson.databind.JsonNode;

/** Разбор update'ов Bot API MAX; общий для long polling и webhook. */
final class MaxUpdateParser {

    private MaxUpdateParser() {
    }

    /** @return событие для диалога или null, если оно не требует обработки */
    static IncomingUpdate parse(JsonNode update) {
        String type = update.path("update_type").asText("");
        return switch (type) {
            case "bot_started" -> parseBotStarted(update);
            case "message_created" -> parseMessage(update);
            default -> null;
        };
    }

    private static IncomingUpdate parseBotStarted(JsonNode update) {
        if (!update.hasNonNull("chat_id")) {
            return null;
        }
        String chatId = update.get("chat_id").asText();
        return new IncomingUpdate(chatId, chatId, displayName(update.path("user")),
                MaxBotService.START_COMMAND, "start:" + chatId + ":" + update.path("timestamp").asText(""));
    }

    private static IncomingUpdate parseMessage(JsonNode update) {
        JsonNode message = update.path("message");
        JsonNode sender = message.path("sender");
        if (sender.path("is_bot").asBoolean(false)) {
            return null;
        }
        String text = message.path("body").hasNonNull("text") ? message.path("body").get("text").asText() : null;
        String chatId = message.path("recipient").hasNonNull("chat_id")
                ? message.path("recipient").get("chat_id").asText() : null;
        if (text == null || chatId == null) {
            return null;
        }
        String mid = message.path("body").hasNonNull("mid") ? message.path("body").get("mid").asText() : null;
        return new IncomingUpdate(chatId, chatId, displayName(sender), text, mid == null ? null : "msg:" + mid);
    }

    private static String displayName(JsonNode user) {
        String first = user.path("first_name").asText("");
        String last = user.path("last_name").asText("");
        String name = (first + " " + last).trim();
        return name.isEmpty() ? user.path("name").asText("") : name;
    }
}
