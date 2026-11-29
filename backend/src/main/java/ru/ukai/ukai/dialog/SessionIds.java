package ru.ukai.ukai.dialog;

/**
 * Единые правила формирования идентификаторов диалоговых сессий:
 * один канал — один префикс, чтобы сессии MAX и звонков не пересекались.
 */
public final class SessionIds {

    public static final String MAX_PREFIX = "max:";
    public static final String VOICE_PREFIX = "call:";

    public static String forMax(String chatId) {
        return MAX_PREFIX + chatId;
    }

    public static String forVoice(String callId) {
        return VOICE_PREFIX + callId;
    }

    private SessionIds() {
    }
}
