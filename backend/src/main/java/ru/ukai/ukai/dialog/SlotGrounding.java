package ru.ukai.ukai.dialog;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Проверка ответа LLM по тексту жителя (ТЗ §4.5: «не допускать выдуманных адресов и контактов»).
 *
 * <p>Значение принимается, только если подтверждается тем, что житель действительно написал.
 * Строки-пустышки вроде {@code "null"} отбрасываются. Не прошедшее проверку поле не попадает
 * в заявку — автомат диалога спросит его у жителя заново.
 */
public final class SlotGrounding {

    private static final Set<String> NULLISH = Set.of(
            "null", "none", "nil", "n/a", "na", "undefined", "unknown", "-", "—", "–",
            "не указано", "не указан", "неизвестно", "нет данных");
    private static final Set<String> ADDRESS_STOP = Set.of(
            "ул", "улица", "дом", "пр", "проспект", "пер", "переулок", "корп", "корпус",
            "кв", "квартира", "бул", "бульвар", "наб", "набережная", "шоссе", "площадь", "город");
    private static final Pattern WORD_OR_NUMBER = Pattern.compile("[a-zа-я]{3,}|\\d+");
    private static final Pattern WORD = Pattern.compile("[a-zа-я]{4,}");

    private SlotGrounding() {
    }

    /** Возвращает только подтверждённые слоты. category/meter_type проходят без привязки к тексту. */
    public static Map<String, String> ground(Map<String, String> slots, String residentText) {
        Map<String, String> out = new HashMap<>();
        if (slots == null || slots.isEmpty()) {
            return out;
        }
        String text = normalize(residentText);
        for (Map.Entry<String, String> e : slots.entrySet()) {
            String value = clean(e.getValue());
            if (value == null) {
                continue;
            }
            String grounded = switch (e.getKey()) {
                case "address" -> groundAddress(value, text);
                case "apartment" -> groundApartment(value, text);
                case "phone" -> groundPhone(value, residentText);
                case "name" -> tokensPresent(value, text) ? value : null;
                case "description" -> groundDescription(value, text);
                case "meter_value" -> groundMeterValue(value, text);
                case "meter_type", "category" -> value;
                default -> null; // неизвестные поля не пропускаем
            };
            if (grounded != null) {
                out.put(e.getKey(), grounded);
            }
        }
        return out;
    }

    /** Убирает пустые значения и строки «null» от модели. */
    static String clean(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        if (v.isEmpty() || NULLISH.contains(v.toLowerCase(Locale.ROOT))) {
            return null;
        }
        return v;
    }

    static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("\\s+", " ").trim();
    }

    static String groundAddress(String value, String text) {
        if (!value.matches(".*\\d.*")) {
            return null; // адрес без номера дома не принимаем
        }
        return tokensPresent(value, text) ? value : null;
    }

    static String groundApartment(String value, String text) {
        Matcher m = Pattern.compile("\\d+").matcher(value);
        if (!m.find()) {
            return null;
        }
        return hasNumber(m.group(), text) ? m.group() : null;
    }

    static String groundPhone(String value, String rawText) {
        String digits = value.replaceAll("\\D", "");
        if (digits.length() < 10) {
            return null;
        }
        String tail = digits.substring(digits.length() - 10);
        String textDigits = rawText == null ? "" : rawText.replaceAll("\\D", "");
        return textDigits.contains(tail) ? value : null;
    }

    /** Краткое описание от модели принимается, если ≥60% смысловых слов есть в тексте жителя. */
    static String groundDescription(String value, String text) {
        Matcher m = WORD.matcher(normalize(value));
        int total = 0;
        int found = 0;
        while (m.find()) {
            total++;
            String w = m.group();
            if (text.contains(w.substring(0, Math.min(5, w.length())))) {
                found++;
            }
        }
        return total > 0 && found * 10 >= total * 6 ? value : null;
    }

    static String groundMeterValue(String value, String text) {
        Matcher m = Pattern.compile("\\d+").matcher(value);
        boolean any = false;
        while (m.find()) {
            any = true;
            if (!hasNumber(m.group(), text)) {
                return null;
            }
        }
        return any ? value : null;
    }

    private static boolean tokensPresent(String value, String text) {
        Matcher m = WORD_OR_NUMBER.matcher(normalize(value));
        boolean any = false;
        while (m.find()) {
            String token = m.group();
            if (ADDRESS_STOP.contains(token)) {
                continue;
            }
            any = true;
            if (Character.isDigit(token.charAt(0))) {
                if (!hasNumber(token, text)) {
                    return false;
                }
            } else if (!text.contains(token.substring(0, Math.min(5, token.length())))) {
                return false;
            }
        }
        return any;
    }

    private static boolean hasNumber(String number, String text) {
        return Pattern.compile("(?<!\\d)" + Pattern.quote(number) + "(?!\\d)").matcher(text).find();
    }
}
