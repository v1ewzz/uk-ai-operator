package ru.ukai.ukai;

import org.junit.jupiter.api.Test;
import ru.ukai.ukai.dialog.DialogSlots;
import ru.ukai.ukai.llm.LlmClient;
import ru.ukai.ukai.llm.MockLlmClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class MockLlmClientTest {

    private final MockLlmClient llm = new MockLlmClient();

    @Test
    void classifiesPlumbing() {
        LlmClient.LlmAnalysis a = llm.analyze("Протекает труба под раковиной",
                DialogSlots.empty(), "collecting");
        assertEquals("request", a.intent());
        assertEquals("plumbing", a.category());
    }

    @Test
    void extractsAddressApartmentAndPhone() {
        LlmClient.LlmAnalysis a = llm.analyze(
                "ул Ленина 10 кв 5, телефон +7 912 345-67-89",
                DialogSlots.empty(), "collecting");
        assertNotNull(a.slots().get("address"));
        assertEquals("5", a.slots().get("apartment"));
        assertEquals("+79123456789", a.slots().get("phone"));
    }

    @Test
    void detectsMeterReading() {
        LlmClient.LlmAnalysis a = llm.analyze("передать показания, горячая вода 148",
                DialogSlots.empty(), "collecting");
        assertEquals("meter_reading", a.intent());
        assertEquals("148", a.slots().get("meter_value"));
        assertEquals("hot_water", a.slots().get("meter_type"));
    }

    @Test
    void detectsStatusInquiry() {
        LlmClient.LlmAnalysis a = llm.analyze("какой статус заявки 1257?",
                DialogSlots.empty(), "collecting");
        assertEquals("status_inquiry", a.intent());
    }
}
