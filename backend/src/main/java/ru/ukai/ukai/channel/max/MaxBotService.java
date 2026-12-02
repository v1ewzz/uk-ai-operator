package ru.ukai.ukai.channel.max;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import ru.ukai.ukai.config.AppProperties;
import ru.ukai.ukai.dialog.BotReply;
import ru.ukai.ukai.dialog.DialogEngine;
import ru.ukai.ukai.notify.NotificationService;

import java.util.List;

/**
 * Бот MAX (ТЗ §3): входящее сообщение жителя → диалог → заявка →
 * ответ с номером; плюс доставка уведомлений о смене статуса.
 */
@Service
public class MaxBotService {

    private static final Logger log = LoggerFactory.getLogger(MaxBotService.class);
    private static final String CHANNEL = "max";
    /** Служебный текст события «пользователь нажал Начать» (bot_started). */
    static final String START_COMMAND = "/start";
    static final String GREETING = "Здравствуйте! Я помогу оформить обращение в управляющую компанию. "
            + "Опишите проблему одним сообщением: что случилось, адрес и номер квартиры.";

    private final DialogEngine dialogEngine;
    private final NotificationService notifications;
    private final ObjectProvider<MaxTransport> transports;
    private final AppProperties props;
    private final UpdateDeduplicator deduplicator = new UpdateDeduplicator(5000);

    public MaxBotService(DialogEngine dialogEngine, NotificationService notifications,
                         ObjectProvider<MaxTransport> transports, AppProperties props) {
        this.dialogEngine = dialogEngine;
        this.notifications = notifications;
        this.transports = transports;
        this.props = props;
    }

    @PostConstruct
    void init() {
        MaxTransport transport = transports.getIfAvailable();
        if (transport instanceof MaxApiTransport api) {
            api.start(this::handleUpdate);
        } else if (transport instanceof MockMaxTransport mock) {
            mock.setHandler(this::handleUpdate);
        } else {
            log.warn("Канал MAX отключён: транспорт не настроен (mode={})", props.max().mode());
        }
    }

    public void handleUpdate(IncomingUpdate update) {
        if (!deduplicator.firstTime(update.messageId())) {
            log.debug("Повторная доставка события MAX {} — пропускаю", update.messageId());
            return;
        }
        try {
            if (START_COMMAND.equals(update.text())) {
                transports.getIfAvailable().sendMessage(update.chatId(), GREETING);
                return;
            }
            BotReply reply = dialogEngine.handle(CHANNEL, ru.ukai.ukai.dialog.SessionIds.forMax(update.chatId()),
                    update.contact(), update.senderName(), update.text());
            if (reply.text() != null && !reply.text().isBlank()) {
                transports.getIfAvailable().sendMessage(update.chatId(), reply.text());
            }
        } catch (Exception e) {
            log.error("Не удалось обработать сообщение MAX от chat {}: {}", update.chatId(), e.getMessage(), e);
            try {
                transports.getIfAvailable().sendMessage(update.chatId(),
                        "Извините, произошла техническая ошибка. Попробуйте повторить обращение.");
            } catch (Exception sendError) {
                log.error("Не удалось уведомить жителя {} об ошибке: {}", update.chatId(), sendError.getMessage());
            }
        }
    }

    /** Обратный путь: уведомления о смене статуса (ТЗ §6). */
    @Scheduled(fixedDelay = 3000)
    public void deliverPendingNotifications() {
        MaxTransport transport = transports.getIfAvailable();
        if (transport == null) {
            return;
        }
        List<NotificationService.Notification> pending = notifications.pendingForChannel(CHANNEL);
        for (NotificationService.Notification n : pending) {
            try {
                if (n.contact() == null || n.contact().isBlank()) {
                    notifications.markFailed(n.id(), "Нет контакта жителя");
                    continue;
                }
                transport.sendMessage(n.contact(), n.message());
                notifications.markSent(n.id());
            } catch (Exception e) {
                notifications.markFailed(n.id(), e.getMessage());
            }
        }
    }
}
