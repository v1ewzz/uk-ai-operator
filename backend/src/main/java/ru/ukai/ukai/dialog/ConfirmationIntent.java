package ru.ukai.ukai.dialog;

import java.util.Locale;
import java.util.Set;

/**
 * Разбор ответа жителя на «Всё верно, отправляю заявку?».
 *
 * <p>Сравнение по словам целиком, а не по префиксу: «данные неверные» или
 * «около подъезда течёт» больше не считаются согласием.
 */
public enum ConfirmationIntent {
    YES, NO, OTHER;

    private static final Set<String> YES_WORDS = Set.of(
            "да", "ага", "угу", "верно", "правильно", "подтверждаю", "ок", "окей", "ok", "хорошо",
            "отправляй", "отправить", "конечно", "давай", "все");
    private static final Set<String> NO_PHRASES = Set.of(
            "нет", "неверно", "не верно", "не так", "нет не так", "нет неверно", "ошибка", "ошибся",
            "изменить", "исправить", "исправь");

    public static ConfirmationIntent parse(String text) {
        if (text == null) {
            return OTHER;
        }
        String normalized = text.toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) {
            return OTHER;
        }
        if (NO_PHRASES.contains(normalized)) {
            return NO;
        }
        String[] words = normalized.split(" ");
        if (words.length > 4) {
            return OTHER;
        }
        boolean hasStrongYes = false;
        for (String w : words) {
            if (!YES_WORDS.contains(w)) {
                return OTHER;
            }
            if (!w.equals("все")) {
                hasStrongYes = true;
            }
        }
        return hasStrongYes ? YES : OTHER;
    }
}
