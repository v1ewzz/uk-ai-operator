package ru.ukai.ukai.delivery;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import ru.ukai.ukai.intake.RequestRow;

/**
 * Заготовка назначения «CRM через API» (Вариант C из ТЗ §6).
 * В прототипе только журналирует payload — подключение конкретной CRM
 * не переписывает каналы, меняется только этот адаптер.
 */
@Component
public class CrmDestination implements Destination {

    public static final String KEY = "crm";
    private static final Logger log = LoggerFactory.getLogger(CrmDestination.class);

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public DeliveryResult deliver(RequestRow request, int attempt) {
        log.info("[CRM-stub] Заявка #{} от {}: адрес={}, категория={} — payload подготовлен к отправке по API",
                request.getSeq(), request.getSource(), request.getAddress(), request.getCategory());
        return DeliveryResult.ok();
    }
}
