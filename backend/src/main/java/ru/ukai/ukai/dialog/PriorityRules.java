package ru.ukai.ukai.dialog;

import ru.ukai.ukai.common.Priorities;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Срочность заявки по словам жителя. Аварийные случаи определяются правилами,
 * а не только моделью: LLM может ошибиться или быть недоступна.
 */
public final class PriorityRules {

    private static final Pattern EMERGENCY = Pattern.compile(
            "прорвал|затопил|затопля|хлещет|запах газа|пахнет газом|утечк\\w* газа|пожар|горит|дым|"
                    + "искрит|замыкани|застрял\\w* в лифте|обрушен");
    private static final Pattern HIGH = Pattern.compile(
            "течет|протекает|нет воды|нет света|нет отоплени|не работает лифт|не греет|холодные батареи");

    public static final String EMERGENCY_NOTE =
            "Если есть угроза жизни или здоровью (запах газа, пожар, искрит проводка, человек застрял в лифте), "
                    + "сразу позвоните по номеру 112.";

    private PriorityRules() {
    }

    public static String evaluate(String residentText) {
        String t = residentText == null ? "" : residentText.toLowerCase(Locale.ROOT).replace('ё', 'е');
        if (EMERGENCY.matcher(t).find()) {
            return Priorities.EMERGENCY;
        }
        if (HIGH.matcher(t).find()) {
            return Priorities.HIGH;
        }
        return Priorities.NORMAL;
    }
}
