package ru.ukai.ukai;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import ru.ukai.ukai.common.CanonicalRequest;
import ru.ukai.ukai.dialog.BotReply;
import ru.ukai.ukai.dialog.DialogEngine;
import ru.ukai.ukai.dialog.DialogSlots;
import ru.ukai.ukai.dialog.SessionRepository;
import ru.ukai.ukai.dialog.SessionState;
import ru.ukai.ukai.intake.IntakeResult;
import ru.ukai.ukai.intake.RequestIntakeService;
import ru.ukai.ukai.intake.RequestRepository;
import ru.ukai.ukai.intake.RequestRow;
import ru.ukai.ukai.llm.LlmClient;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Сквозной сценарий ТЗ §8.A/B на уровне автомата диалога:
 * житель описывает проблему → бот уточняет → заявка создаётся.
 */
class DialogEngineTest {

    private SessionRepository sessions;
    private RequestIntakeService intake;
    private RequestRepository requests;
    private DialogEngine engine;

    private final LlmClient llm = new ru.ukai.ukai.llm.MockLlmClient();

    @BeforeEach
    void setUp() {
        sessions = mock(SessionRepository.class);
        intake = mock(RequestIntakeService.class);
        requests = mock(RequestRepository.class);
        // stateful-мок: диалог помнит состояние между ходами, как настоящая БД
        Map<String, SessionState> store = new java.util.HashMap<>();
        when(sessions.find(any())).thenAnswer(
                inv -> java.util.Optional.ofNullable(store.get(inv.getArgument(0))));
        org.mockito.Mockito.doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(4));
            return null;
        }).when(sessions).save(any(), any(), any(), any(), any());
        when(intake.submit(any())).thenReturn(new IntakeResult(
                true, false, UUID.randomUUID(), 1257, "success", List.of()));
        engine = new DialogEngine(sessions, llm, intake, requests);
    }

    private String dialog(String text) {
        return engine.handle("max", "max:1", "1", "Иван", text).text();
    }

    @Test
    void fullRequestFlowCreatesRequest() {
        String r1 = dialog("Протекает труба под раковиной");
        assertTrue(r1.contains("адрес"), r1);

        String r2 = dialog("ул Ленина 10 кв 5");
        assertTrue(r2.contains("квартир"), r2);

        String r3 = dialog("нет");
        assertTrue(r3.contains("зовут") || r3.contains("телефон"), r3);

        String r4 = dialog("не хочу оставлять");
        assertTrue(r4.contains("Всё верно"), r4);

        String r5 = dialog("да");
        assertTrue(r5.contains("001257"), r5);

        ArgumentCaptor<CanonicalRequest> captor = ArgumentCaptor.forClass(CanonicalRequest.class);
        org.mockito.Mockito.verify(intake).submit(captor.capture());
        CanonicalRequest submitted = captor.getValue();
        assertEquals("max", submitted.source());
        assertEquals("plumbing", submitted.category());
        assertEquals("ул. Ленина, д. 10", submitted.property().address());
        assertEquals("5", submitted.property().apartment());
        assertTrue(submitted.description().toLowerCase().contains("труба"));
    }

    @Test
    void meterReadingFlow() {
        String r1 = dialog("передать показания, горячая вода 148");
        assertTrue(r1.contains("адрес"), r1);

        String r2 = dialog("ул Ленина 10 кв 5");
        assertTrue(r2.contains("приняты"), r2);

        ArgumentCaptor<CanonicalRequest> captor = ArgumentCaptor.forClass(CanonicalRequest.class);
        org.mockito.Mockito.verify(intake).submit(captor.capture());
        CanonicalRequest submitted = captor.getValue();
        assertEquals("meter_reading", submitted.category());
        assertEquals("148", submitted.metadata().get("meter_value"));
    }

    @Test
    void statusInquiryAnswersFromRepository() {
        RequestRow row = new RequestRow();
        row.setId(UUID.randomUUID());
        row.setSeq(1257);
        row.setStatus("in_progress");
        when(requests.findBySeq(1257L)).thenReturn(Optional.of(row));

        String reply = dialog("какой статус заявки 1257?");
        assertTrue(reply.contains("В работе"), reply);
        assertFalse(reply.contains("принята"));
    }

    @Test
    void duplicateConfirmationDoesNotInventAddress() {
        // вторая заявка в том же диалоге: после сброса имя и телефон сохраняются
        dialog("Отопление не работает");
        dialog("ул Ленина 10");
        dialog("нет");
        dialog("не хочу оставлять");
        dialog("да");

        ArgumentCaptor<CanonicalRequest> captor = ArgumentCaptor.forClass(CanonicalRequest.class);
        org.mockito.Mockito.verify(intake).submit(captor.capture());
        // адрес только тот, что назвал житель — никаких выдуманных данных
        assertEquals("ул. Ленина, д. 10", captor.getValue().property().address());
    }
}
