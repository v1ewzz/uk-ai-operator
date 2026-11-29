package ru.ukai.ukai.intake;

import org.springframework.stereotype.Service;
import ru.ukai.ukai.common.NotFoundException;
import ru.ukai.ukai.common.Statuses;
import ru.ukai.ukai.notify.NotificationService;

import java.util.UUID;

/**
 * Обработка заявки после передачи: актуальный статус ведёт место назначения
 * (ТЗ §6). Здесь журнал на сервере вендора — диспетчер меняет статус в UI,
 * канал получает обновление через обратный путь (уведомления).
 */
@Service
public class RequestStatusService {

    private final RequestRepository requests;
    private final NotificationService notifications;

    public RequestStatusService(RequestRepository requests, NotificationService notifications) {
        this.requests = requests;
        this.notifications = notifications;
    }

    public RequestRow changeStatus(UUID requestId, String newStatus, String comment,
                                   String actor, String assignee) {
        if (!Statuses.ALL.contains(newStatus)) {
            throw new IllegalArgumentException("Недопустимый статус: " + newStatus);
        }
        RequestRow row = requests.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Заявка не найдена: " + requestId));
        requests.updateStatus(requestId, newStatus, assignee);
        requests.addHistory(requestId, newStatus, comment, actor != null ? actor : "диспетчер");
        notifications.enqueue(row, newStatus, comment);
        return requests.findById(requestId).orElse(row);
    }
}
