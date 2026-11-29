package ru.ukai.ukai.dialog;

import java.util.Map;

/** Собранные в диалоге сведения о будущем заявке. */
public record DialogSlots(
        String address,
        String apartment,
        String name,
        String phone,
        String description,
        String category,
        String meterType,
        String meterValue
) {

    public static DialogSlots empty() {
        return new DialogSlots(null, null, null, null, null, null, null, null);
    }

    public DialogSlots merge(Map<String, String> updates) {
        if (updates == null || updates.isEmpty()) {
            return this;
        }
        return new DialogSlots(
                pick(updates.get("address"), address),
                pick(updates.get("apartment"), apartment),
                pick(updates.get("name"), name),
                pick(updates.get("phone"), phone),
                pick(updates.get("description"), description),
                pick(updates.get("category"), category),
                pick(updates.get("meter_type"), meterType),
                pick(updates.get("meter_value"), meterValue));
    }

    private static String pick(String incoming, String existing) {
        if (incoming == null || incoming.isBlank()) {
            return existing;
        }
        if (existing == null || existing.isBlank()) {
            return incoming;
        }
        // новое значение важнее: житель исправил данные
        return incoming;
    }

    public DialogSlots withCategory(String newCategory) {
        if (newCategory == null || newCategory.isBlank()) {
            return this;
        }
        return new DialogSlots(address, apartment, name, phone, description, newCategory,
                meterType, meterValue);
    }
}
