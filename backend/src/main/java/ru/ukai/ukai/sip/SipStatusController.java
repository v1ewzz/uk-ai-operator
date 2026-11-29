package ru.ukai.ukai.sip;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Заготовка SIP-адаптера (ТЗ §4.1): при появлении SIP-транка
 * (Zadarma, VoipCloud и т.п.) этот модуль превращается в приём
 * входящих звонков — сигналинг и медиа попадают в тот же
 * диалоговый автомат, что и браузерный звонок.
 */
@RestController
@RequestMapping("/api/v1/sip")
public class SipStatusController {

    @Value("${app.sip.host:}")
    private String host;

    @Value("${app.sip.username:}")
    private String username;

    @GetMapping("/status")
    public Map<String, Object> status() {
        boolean configured = host != null && !host.isBlank();
        return Map.of(
                "configured", configured,
                "host", host != null ? host : "",
                "username", username != null ? username : "",
                "note", configured
                        ? "SIP-адаптер подготовлен: настройте маршрутизацию транка на /ws/voice-медиапоток"
                        : "SIP не настроен: звонки принимаются браузерным каналом");
    }
}
