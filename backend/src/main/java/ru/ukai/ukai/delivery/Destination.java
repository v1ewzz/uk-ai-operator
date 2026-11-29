package ru.ukai.ukai.delivery;

import ru.ukai.ukai.intake.RequestRow;

/**
 * Место назначения заявки (ТЗ §6): БД, Excel-файл, CRM через API.
 * Замена адаптера не требует изменений в каналах.
 */
public interface Destination {

    /** Ключ назначения: database | excel | crm. */
    String key();

    DeliveryResult deliver(RequestRow request, int attempt);
}
