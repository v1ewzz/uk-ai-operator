package ru.ukai.ukai;

import org.junit.jupiter.api.Test;
import ru.ukai.ukai.dialog.PriorityRules;
import ru.ukai.ukai.dialog.SlotGrounding;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ТЗ §4.5: значения, которых житель не называл, не попадают в заявку. */
class SlotGroundingTest {

    @Test
    void keepsValuesConfirmedByResidentText() {
        Map<String, String> out = SlotGrounding.ground(Map.of(
                "address", "ул. Ленина, д. 10", "apartment", "кв. 5", "phone", "+7 999 123-45-67"),
                "Живу на ул Ленина 10 кв 5, тел 8 999 123 45 67");
        assertEquals("ул. Ленина, д. 10", out.get("address"));
        assertEquals("5", out.get("apartment"));
        assertEquals("+7 999 123-45-67", out.get("phone"));
    }

    @Test
    void dropsInventedValues() {
        Map<String, String> out = SlotGrounding.ground(Map.of(
                "address", "ул. Пушкина, 7", "apartment", "99", "phone", "+7 999 000-11-22", "name", "Пётр"),
                "Течёт труба");
        assertTrue(out.isEmpty(), out.toString());
    }

    @Test
    void dropsAddressWithWrongHouseNumber() {
        assertFalse(SlotGrounding.ground(Map.of("address", "ул. Ленина, 11"), "ул Ленина 10").containsKey("address"));
        assertFalse(SlotGrounding.ground(Map.of("address", "ул. Ленина"), "ул Ленина 10").containsKey("address"));
    }

    @Test
    void dropsNullishStrings() {
        Map<String, String> in = new HashMap<>();
        in.put("address", "null");
        in.put("phone", "-");
        in.put("name", "none");
        assertTrue(SlotGrounding.ground(in, "ул Ленина 10").isEmpty());
    }

    @Test
    void priorityRules() {
        assertEquals("emergency", PriorityRules.evaluate("Пахнет газом в подъезде"));
        assertEquals("emergency", PriorityRules.evaluate("Прорвало трубу"));
        assertEquals("high", PriorityRules.evaluate("Нет воды с утра"));
        assertEquals("normal", PriorityRules.evaluate("Перегорела лампочка"));
    }
}
