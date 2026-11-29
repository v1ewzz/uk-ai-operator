package ru.ukai.ukai.common;

import java.util.Set;

/** Каналы приёма обращений. Поле source канонического формата (ТЗ §5). */
public final class Channels {

    public static final String MAX = "max";
    public static final String PHONE = "phone";
    public static final String WEB_FORM = "web_form";
    public static final String EMAIL = "email";

    public static final Set<String> ALL = Set.of(MAX, PHONE, WEB_FORM, EMAIL);

    public static String displayName(String source) {
        return switch (source) {
            case MAX -> "MAX";
            case PHONE -> "Телефония";
            case WEB_FORM -> "Сайт";
            case EMAIL -> "Email";
            default -> source;
        };
    }

    private Channels() {
    }
}
