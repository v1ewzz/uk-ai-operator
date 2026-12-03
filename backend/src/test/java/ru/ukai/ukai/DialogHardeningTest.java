package ru.ukai.ukai;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import ru.ukai.ukai.common.CanonicalRequest;
import ru.ukai.ukai.dialog.DialogEngine;
import ru.ukai.ukai.dialog.SessionRepository;
import ru.ukai.ukai.dialog.SessionState;
import ru.ukai.ukai.intake.IntakeResult;
import ru.ukai.ukai.intake.RequestIntakeService;
import ru.ukai.ukai.intake.RequestRepository;
import ru.ukai.ukai.llm.LlmClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Защита диалога: выдумки LLM, ложные подтверждения, срочность, честный ответ при ошибке доставки. */
class DialogHardeningTest {

    private SessionRepository sessions;
    private RequestIntakeService intake;
    private Map<String, SessionState> store;
    private DialogEngine engine;

    @BeforeEach
    void setUp() {
        sessions = mock(SessionRepository.class);
        intake = mock(RequestIntakeService.class);
        store = new HashMap<>();
        when(sessions.find(any())).thenAnswer(inv -> java.util.Optional.ofNullable(store.get(inv.getArgument(0))));
        org.mockito.Mockito.doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(4));
            return null;
        }).when(sessions).save(any(), any(), any(), any(), any());
        when(intake.submit(any())).thenReturn(new IntakeResult(
                true, false, UUID.randomUUID(), 1257, "success", List.of()));
        engine = new DialogEngine(sessions, new ru.ukai.ukai.llm.MockLlmClient(), intake, mock(RequestRepository.class));
    }

    private String dialog(String text) {
        return engine.handle("max", "max:1", "1", "Иван", text).text();
    }

    private void fillUntilConfirmation(String firstMessage) {
        dialog(firstMessage);
        dialog("ул Ленина 10 кв 5");
        dialog("нет");
        dialog("не хочу оставлять");
    }

    @Test
    void wordsStartingWithYesDoNotConfirm() {
        fillUntilConfirmation("Протекает труба под раковиной");
        dialog("данные неверные, адрес другой");
        verify(intake, never()).submit(any());
    }

    @Test
    void repeatedYesAfterSubmitDoesNotCreateSecondRequest() {
        fillUntilConfirmation("Протекает труба под раковиной");
        dialog("да");
        String reply = dialog("да");
        verify(intake, times(1)).submit(any());
        assertTrue(reply.contains("нет заявки"), reply);
    }

    @Test
    void emergencyPriorityIsSetByRules() {
        dialog("Прорвало трубу, ул Ленина 10 кв 5");
        dialog("нет");
        String confirm = dialog("не хочу оставлять");
        assertTrue(confirm.contains("112"), confirm);
        dialog("да");
        ArgumentCaptor<CanonicalRequest> captor = ArgumentCaptor.forClass(CanonicalRequest.class);
        verify(intake).submit(captor.capture());
        assertEquals("emergency", captor.getValue().priority());
    }

    @Test
    void bareNumberIsAcceptedAsApartment() {
        dialog("Течёт кран на кухне");
        dialog("ул Ленина 10");
        dialog("25");
        dialog("не хочу оставлять");
        dialog("да");
        ArgumentCaptor<CanonicalRequest> captor = ArgumentCaptor.forClass(CanonicalRequest.class);
        verify(intake).submit(captor.capture());
        assertEquals("25", captor.getValue().property().apartment());
    }

    @Test
    void inventedLlmSlotsAreDropped() {
        LlmClient liar = (text, slots, phase) -> new LlmClient.LlmAnalysis("request", new HashMap<>(Map.of(
                "address", "ул. Пушкина, 7", "apartment", "99", "phone", "+7 999 000-11-22")), "plumbing");
        engine = new DialogEngine(sessions, liar, intake, mock(RequestRepository.class));
        String reply = dialog("Течёт труба");
        assertTrue(reply.contains("адрес"), reply);
        assertNull(store.get("max:1").getSlots().address());
        assertNull(store.get("max:1").getSlots().apartment());
        assertNull(store.get("max:1").getSlots().phone());
    }

    @Test
    void deliveryErrorIsNotReportedAsSuccess() {
        when(intake.submit(any())).thenReturn(new IntakeResult(
                true, false, UUID.randomUUID(), 1257, "error", List.of()));
        fillUntilConfirmation("Протекает труба под раковиной");
        String reply = dialog("да");
        assertTrue(reply.contains("001257"), reply);
        assertTrue(reply.contains("не удалось"), reply);
        assertTrue(!reply.contains("принята и передана"), reply);
    }
}
