package ru.ukai.ukai.llm;

import org.springframework.stereotype.Component;
import ru.ukai.ukai.dialog.DialogSlots;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Песочница языковой модели: эвристики на регулярных выражениях.
 * Используется в режиме APP_MODE=sandbox; реальные модели
 * ([[GigaChatClient]], [[YandexGptClient]]) включаются ключами.
 */
@Component
public class MockLlmClient implements LlmClient {

    private static final Pattern STREET = Pattern.compile(
            "(?:ул\\.?|улица|проспект|пр-т|пр\\.?)\\s+([А-ЯЁа-яё]+(?:\\s+[А-ЯЁа-яё]+)?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HOUSE_NUMBER = Pattern.compile("(\\d+[А-Яа-я]?)");
    private static final Pattern APARTMENT = Pattern.compile("(?:кв\\.?|квартира)\\s*(\\d+[А-Яа-я]?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE = Pattern.compile(
            "(?:\\+7|8)[\\s\\-()]?\\d{3}[\\s\\-)]?\\d{3}[\\s\\-]?\\d{2}[\\s\\-]?\\d{2}");
    private static final Pattern NAME = Pattern.compile(
            "(?:меня зовут|моя фамилия|это)\\s+([А-ЯЁ][а-яё]+(?:\\s+[А-ЯЁ][а-яё]+)?)");
    private static final Pattern METER_VALUE = Pattern.compile("(\\d+[.,]?\\d*)\\s*(?:куб|м3|м³|квт|кВт|л)?");

    @Override
    public LlmAnalysis analyze(String userText, DialogSlots currentSlots, String phase) {
        String text = userText == null ? "" : userText.toLowerCase();

        if (isStatusInquiry(text)) {
            return LlmAnalysis.empty("status_inquiry");
        }
        if (isMeterReading(text, currentSlots)) {
            return new LlmAnalysis("meter_reading", extractSlots(userText, true), detectCategory(text));
        }
        return new LlmAnalysis("request", extractSlots(userText, false), detectCategory(text));
    }

    private boolean isStatusInquiry(String text) {
        boolean aboutStatus = text.contains("статус") || text.contains("где заявк")
                || text.contains("номер заявк") || text.contains("когда придут")
                || text.contains("проверить заявк");
        boolean hasNumber = text.matches(".*\\d.*") || text.contains("№");
        return aboutStatus && hasNumber;
    }

    private boolean isMeterReading(String text, DialogSlots slots) {
        boolean keywords = text.matches(".*(показани|счётчик|счетчик|квт|м3|м³|куб).*");
        boolean continuing = "meter_reading".equals(slots.category())
                || slots.meterType() != null && slots.meterValue() == null;
        return keywords || continuing;
    }

    private Map<String, String> extractSlots(String text, boolean meterMode) {
        Map<String, String> slots = new HashMap<>();

        String address = extractAddress(text);
        if (address != null) {
            slots.put("address", address);
        }

        Matcher apartment = APARTMENT.matcher(text);
        if (apartment.find()) {
            slots.put("apartment", apartment.group(1));
        }

        Matcher phone = PHONE.matcher(text);
        if (phone.find()) {
            slots.put("phone", phone.group().replaceAll("[\\s\\-()]", ""));
        }

        Matcher name = NAME.matcher(text);
        if (name.find()) {
            slots.put("name", capitalize(name.group(1).trim()));
        }

        if (meterMode) {
            Matcher value = METER_VALUE.matcher(text);
            if (value.find()) {
                slots.put("meter_value", value.group(1).replace(',', '.'));
            }
            if (text.contains("горяч") || text.contains("гвс")) {
                slots.put("meter_type", "hot_water");
            } else if (text.contains("холодн") || text.contains("хвс")) {
                slots.put("meter_type", "cold_water");
            } else if (text.contains("электр")) {
                slots.put("meter_type", "electric");
            } else if (text.contains("газ")) {
                slots.put("meter_type", "gas");
            }
        }
        return slots;
    }

    /**
     * Адрес только из текста жителя (ТЗ §3.5 — не допускать выдуманных адресов):
     * «ул Ленина 10 кв 5» → «ул. Ленина, д. 10».
     */
    private String extractAddress(String text) {
        Matcher street = STREET.matcher(text);
        if (!street.find()) {
            return null;
        }
        boolean avenue = text.toLowerCase().matches(".*(проспект|пр-т|пр\\.).*");
        String streetName = street.group(1).trim();
        int afterStreet = street.end();
        Matcher house = HOUSE_NUMBER.matcher(text.substring(afterStreet, Math.min(text.length(), afterStreet + 25)));
        if (!house.find()) {
            return null;
        }
        return (avenue ? "пр-т " : "ул. ") + capitalize(streetName) + ", д. " + house.group(1);
    }

    private String detectCategory(String text) {
        if (text.matches(".*(труб|течёт|течет|протечк|кран|раковин|смесител|унитаз|канализац|сантехник|слив|вода не идёт).*")) {
            return "plumbing";
        }
        if (text.matches(".*(батаре|отоплен|радиатор|холодно дома).*")) {
            return "heating";
        }
        if (text.matches(".*(розетк|электр|проводк|выключател|лампа|свет погас|пробки).*")) {
            return "electricity";
        }
        if (text.matches(".*(лифт).*")) {
            return "elevator";
        }
        if (text.matches(".*(уборк|мусор|дворник|снег|наледь|подъезд не).*")) {
            return "cleaning";
        }
        if (text.matches(".*(крыш|потолок|чердак).*")) {
            return "roof";
        }
        return null;
    }

    private String capitalize(String s) {
        if (s == null || s.isBlank()) {
            return s;
        }
        String trimmed = s.trim();
        return Character.toUpperCase(trimmed.charAt(0)) + trimmed.substring(1);
    }
}
