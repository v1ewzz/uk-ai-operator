package ru.ukai.ukai.delivery;

import org.springframework.stereotype.Component;
import ru.ukai.ukai.intake.RequestRow;

/**
 * Назначение «База данных» (Вариант B из ТЗ §6): заявка уже сохранена в
 * таблице requests — источнике истины, доставка успешна сразу.
 */
@Component
public class DatabaseDestination implements Destination {

    public static final String KEY = "database";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public DeliveryResult deliver(RequestRow request, int attempt) {
        return DeliveryResult.ok();
    }
}
