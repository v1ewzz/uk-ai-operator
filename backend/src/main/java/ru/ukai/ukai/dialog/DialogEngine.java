package ru.ukai.ukai.dialog;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.ukai.ukai.common.CanonicalRequest;
import ru.ukai.ukai.common.Categories;
import ru.ukai.ukai.common.Priorities;
import ru.ukai.ukai.common.Statuses;
import ru.ukai.ukai.intake.IntakeResult;
import ru.ukai.ukai.intake.RequestIntakeService;
import ru.ukai.ukai.intake.RequestRepository;
import ru.ukai.ukai.llm.LlmClient;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Общий конечный автомат диалога для обоих каналов (ТЗ §3.3, §4.5):
 * задаёт уточняющие вопросы по одному, не пропуская выдуманные сведения —
 * в заявку попадают только данные, сказанные жителем.
 */
@Service
public class DialogEngine {

    private static final Logger log = LoggerFactory.getLogger(DialogEngine.class);
    /** Ответ на вопрос о квартире одним номером: «25», «кв. 25», «12а». */
    private static final Pattern BARE_APARTMENT = Pattern.compile("^(?:кв\\.?\\s*)?№?\\s*(\\d{1,4}[а-яА-Яa-zA-Z]?)$");

    private final SessionRepository sessions;
    private final LlmClient llm;
    private final RequestIntakeService intake;
    private final RequestRepository requests;
    /**
     * Блокировки на идентификатор сессии: два сообщения одного диалога
     * (например, житель и параллельное уведомление) не должны мешать
     * друг другу менять состояние read-modify-write.
     */
    private final Map<String, Object> sessionLocks = new ConcurrentHashMap<>();

    public DialogEngine(SessionRepository sessions, LlmClient llm,
                        RequestIntakeService intake, RequestRepository requests) {
        this.sessions = sessions;
        this.llm = llm;
        this.intake = intake;
        this.requests = requests;
    }

    public BotReply handle(String channel, String sessionId, String contact,
                           String residentName, String userText) {
        Object lock = sessionLocks.computeIfAbsent(sessionId, k -> new Object());
        synchronized (lock) {
            try {
                return doHandle(channel, sessionId, contact, residentName, userText);
            } finally {
                // сессий ограниченное число, но чистим пустые, чтобы не копить
                if (sessionLocks.size() > 10_000) {
                    sessionLocks.clear();
                }
            }
        }
    }

    private BotReply doHandle(String channel, String sessionId, String contact,
                              String residentName, String userText) {
        SessionState state = sessions.find(sessionId).orElseGet(SessionState::new);
        state.addTurn("resident", userText);

        DialogSlots mergedSlots = state.getSlots();
        if (mergedSlots.name() == null && residentName != null && !residentName.isBlank()) {
            Map<String, String> nameOnly = new HashMap<>();
            nameOnly.put("name", residentName);
            mergedSlots = mergedSlots.merge(nameOnly);
        }

        BotReply reply;
        if (state.getPhase() == SessionState.Phase.COLLECTING && isBlank(state.getSlots().description())
                && state.getPendingIntent() == null
                && ConfirmationIntent.parse(userText) != ConfirmationIntent.OTHER) {
            // «да»/«нет» без активной заявки (например, повторное подтверждение) не должно создавать пустое обращение
            reply = new BotReply("Сейчас нет заявки, ожидающей подтверждения. "
                    + "Опишите проблему и адрес, и я оформлю новое обращение.", null, null, false);
        } else if (state.getPhase() == SessionState.Phase.CONFIRM) {
            reply = handleConfirmPhase(state, userText, channel, sessionId, contact);
        } else {
            reply = handleCollectingPhase(state, userText, channel, sessionId, contact);
        }

        state.addTurn("bot", reply.text());
        sessions.save(sessionId, channel, contact, residentName, state);
        return reply;
    }

    private BotReply handleConfirmPhase(SessionState state, String userText,
                                        String channel, String sessionId, String contact) {
        ConfirmationIntent intent = ConfirmationIntent.parse(userText);
        if (intent == ConfirmationIntent.YES) {
            return submitRequest(state, channel, sessionId, contact);
        }
        if (intent == ConfirmationIntent.NO) {
            state.setPhase(SessionState.Phase.COLLECTING);
            state.setSlots(new DialogSlots(null, state.getSlots().apartment(),
                    state.getSlots().name(), state.getSlots().phone(), null, null, null, null));
            return new BotReply("Хорошо. Опишите проблему ещё раз и укажите адрес.", null, null, false);
        }
        // в подтверждении прислали новые данные — вернёмся к сбору
        state.setPhase(SessionState.Phase.COLLECTING);
        return handleCollectingPhase(state, userText, channel, sessionId, contact);
    }

    private BotReply handleCollectingPhase(SessionState state, String userText,
                                           String channel, String sessionId, String contact) {
        DialogSlots slots = state.getSlots();
        LlmClient.LlmAnalysis analysis = llm.analyze(userText, slots, state.getPhase().name().toLowerCase());
        // ответ модели принимаем только в части, подтверждённой словами жителя (ТЗ §4.5)
        Map<String, String> grounded = SlotGrounding.ground(analysis.slots(), residentText(state));
        String category = analysis.category() != null && Categories.ALL.contains(analysis.category())
                ? analysis.category() : null;
        slots = slots.merge(grounded).withCategory(category);
        state.setSlots(slots);

        // начатый сценарий показаний продолжаем, пока житель не скажет иное
        String intent = analysis.intent();
        if ("request".equals(intent) && "meter_reading".equals(state.getPendingIntent())
                && state.getPhase() == SessionState.Phase.COLLECTING) {
            intent = "meter_reading";
        }

        return switch (intent) {
            case "status_inquiry" -> answerStatusInquiry(userText);
            case "meter_reading" -> handleMeterReading(state, userText, channel, sessionId, contact);
            default -> handleRequest(state, userText);
        };
    }

    private BotReply handleRequest(SessionState state, String userText) {
        DialogSlots slots = state.getSlots();
        String category = slots.category();

        if (slots.description() == null || slots.description().isBlank()) {
            state.setSlots(slots.withCategory(category != null ? category : Categories.OTHER)
                    .merge(Map.of("description", userText)));
            state.setPendingIntent("request");
            if (state.getSlots().address() == null) {
                return new BotReply("Принял ваше обращение. Назовите адрес дома и номер квартиры, чтобы я передал заявку.", null, null, false);
            }
            slots = state.getSlots();
        }

        if (slots.address() == null || slots.address().isBlank()) {
            return new BotReply("Не удалось распознать адрес. Назовите его в формате «ул. Ленина, д. 10, кв. 5».", null, null, false);
        }

        if (!state.isApartmentAsked()) {
            state.setApartmentAsked(true);
            return new BotReply("В каком вы живёте квартире? Если адрес уже включает квартиру, просто напишите «нет».", null, null, false);
        }
        if (isBlank(slots.apartment())) {
            Matcher bare = BARE_APARTMENT.matcher(userText == null ? "" : userText.trim());
            if (bare.matches()) {
                state.setSlots(slots.merge(Map.of("apartment", bare.group(1))));
                slots = state.getSlots();
            }
        }
        if (slots.apartment() == null || slots.apartment().isBlank() || "нет".equalsIgnoreCase(slots.apartment())) {
            state.setSlots(new DialogSlots(slots.address(), "-", slots.name(), slots.phone(),
                    slots.description(), slots.category(), slots.meterType(), slots.meterValue()));
            slots = state.getSlots();
        }

        if (!state.isContactAsked()) {
            state.setContactAsked(true);
            return new BotReply("Как вас зовут и какой у вас телефон для связи? Можно написать «не хочу оставлять».", null, null, false);
        }
        if ((slots.name() == null || slots.name().isBlank())
                && matchesDecline(userText)) {
            state.setSlots(new DialogSlots(slots.address(), slots.apartment(), "—", "—",
                    slots.description(), slots.category(), slots.meterType(), slots.meterValue()));
            slots = state.getSlots();
        }
        if (slots.phone() == null || slots.phone().isBlank() || "—".equals(slots.name())) {
            state.setSlots(new DialogSlots(slots.address(), slots.apartment(),
                    slots.name() != null ? slots.name() : "—",
                    "—".equals(slots.phone()) ? "—" : slots.phone(),
                    slots.description(), slots.category(), slots.meterType(), slots.meterValue()));
            slots = state.getSlots();
        }

        state.setPhase(SessionState.Phase.CONFIRM);
        String confirmText = summary(state.getSlots()) + " Всё верно, отправляю заявку?";
        if (Priorities.EMERGENCY.equals(PriorityRules.evaluate(residentText(state)))) {
            confirmText += "\n\n" + PriorityRules.EMERGENCY_NOTE;
        }
        return new BotReply(confirmText, null, null, false);
    }

    private BotReply handleMeterReading(SessionState state, String userText,
                                        String channel, String sessionId, String contact) {
        DialogSlots slots = state.getSlots();
        state.setPendingIntent("meter_reading");

        if (slots.address() == null || slots.address().isBlank()) {
            return new BotReply("Передаю показания счётчиков. Назовите адрес и квартиру, например «ул. Ленина, д. 10, кв. 5».", null, null, false);
        }
        if (slots.meterValue() == null || slots.meterValue().isBlank()) {
            return new BotReply("Назовите показание и тип счётчика, например: «холодная вода 148, горячая 92».", null, null, false);
        }

        // показания приняты: фиксируем запись и создаём заявку для диспетчера
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("channel_session_id", sessionId);
        metadata.put("meter_value", slots.meterValue());
        metadata.put("meter_type", slots.meterType() != null ? slots.meterType() : "unknown");

        CanonicalRequest request = new CanonicalRequest(
                null, channel, OffsetDateTime.now(),
                new CanonicalRequest.Resident(slots.name(), slots.phone(), contact),
                new CanonicalRequest.Property(slots.address(), slots.apartment()),
                Categories.METER_READING,
                "Показания прибора учёта: " + slots.meterType() + " = " + slots.meterValue(),
                "normal",
                new CanonicalRequest.Transcript(List.of(), state.transcriptFullText()),
                null, metadata);
        IntakeResult result = intake.submit(request);
        state.setPhase(SessionState.Phase.DONE);
        state.reset();
        return new BotReply("Показания приняты. Заявка #" + String.format("%06d", result.displayNumber())
                + " создана.", result.externalRequestId(), result.displayNumber(), true);
    }

    private BotReply answerStatusInquiry(String userText) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d{1,6}")
                .matcher(userText.replace("#", " "));
        if (!m.find()) {
            return new BotReply("Назовите номер заявки, например: «статус заявки 1257».", null, null, false);
        }
        long seq = Long.parseLong(m.group());
        return requests.findBySeq(seq)
                .map(row -> new BotReply("Заявка #" + String.format("%06d", seq) + " в статусе «"
                        + Statuses.displayName(row.getStatus()) + "».", row.getId(), seq, false))
                .orElse(new BotReply("Заявка с номером " + seq + " не найдена. Проверьте номер.", null, seq, false));
    }

    private BotReply submitRequest(SessionState state, String channel, String sessionId, String contact) {
        DialogSlots slots = state.getSlots();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("channel_session_id", sessionId);

        CanonicalRequest request = new CanonicalRequest(
                null, channel, OffsetDateTime.now(),
                new CanonicalRequest.Resident(slots.name(), slots.phone(), contact),
                new CanonicalRequest.Property(slots.address(), slots.apartment()),
                slots.category() != null ? slots.category() : Categories.OTHER,
                slots.description(),
                PriorityRules.evaluate(residentText(state)),
                new CanonicalRequest.Transcript(List.of(), state.transcriptFullText()),
                null, metadata);
        IntakeResult result = intake.submit(request);
        log.info("Диалог {} создал заявку #{} через канал {}", sessionId, result.displayNumber(), channel);
        state.setPhase(SessionState.Phase.DONE);
        state.reset();
        String number = String.format("%06d", result.displayNumber());
        // ТЗ §8: ошибка внешней системы не должна превращаться в ложное «передана»
        String text = "error".equals(result.deliveryStatus())
                ? "Заявка #" + number + " зарегистрирована, но передать её во внешнюю систему пока не удалось. "
                + "Диспетчер видит ошибку в журнале и отправит заявку повторно. Сообщу, когда статус изменится."
                : "Заявка #" + number + " принята и передана. Сообщу вам, когда статус изменится.";
        return new BotReply(text, result.externalRequestId(), result.displayNumber(), true);
    }

    private String summary(DialogSlots s) {
        StringBuilder sb = new StringBuilder("Проверьте данные:\n");
        sb.append("Адрес: ").append(s.address());
        if (s.apartment() != null && !"-".equals(s.apartment())) {
            sb.append(", кв. ").append(s.apartment());
        }
        sb.append("\nОбращение: ").append(s.description());
        if (s.category() != null) {
            sb.append("\nКатегория: ").append(Categories.displayName(s.category()));
        }
        if (s.name() != null && !"—".equals(s.name())) {
            sb.append("\nЗаявитель: ").append(s.name());
        }
        return sb.toString();
    }

    private static String residentText(SessionState state) {
        StringBuilder sb = new StringBuilder();
        for (SessionState.Turn t : state.getTurns()) {
            if ("resident".equals(t.speaker()) && t.text() != null) {
                sb.append(t.text()).append('\n');
            }
        }
        return sb.toString();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private boolean matchesDecline(String text) {
        String normalized = text == null ? "" : text.toLowerCase().trim();
        return normalized.matches("(не хочу|не хочу оставлять|не буду|нет|не указывать|пропустить|без телефона).*");
    }
}
