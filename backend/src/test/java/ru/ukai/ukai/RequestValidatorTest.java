package ru.ukai.ukai;

import org.junit.jupiter.api.Test;
import ru.ukai.ukai.common.CanonicalRequest;
import ru.ukai.ukai.common.InvalidRequestException;
import ru.ukai.ukai.common.RequestValidator;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestValidatorTest {

    private final RequestValidator validator = new RequestValidator();

    private CanonicalRequest request(String source, String category, String description,
                                     Map<String, Object> metadata) {
        return new CanonicalRequest(null, source, null, null, null,
                category, description, null, null, null, metadata);
    }

    @Test
    void acceptsValidRequest() {
        assertDoesNotThrow(() -> validator.validate(request("max", "plumbing", "Протекает труба", Map.of())));
    }

    @Test
    void requiresSource() {
        InvalidRequestException e = assertThrows(InvalidRequestException.class,
                () -> validator.validate(request(null, "plumbing", "Протекает труба", Map.of())));
        assertTrue(e.getMessage().contains("source обязательно"));
    }

    @Test
    void rejectsUnknownSource() {
        InvalidRequestException e = assertThrows(InvalidRequestException.class,
                () -> validator.validate(request("telegram", "plumbing", "Протекает труба", Map.of())));
        assertTrue(e.getMessage().contains("Недопустимое значение source"));
    }

    @Test
    void rejectsUnknownCategory() {
        assertThrows(InvalidRequestException.class,
                () -> validator.validate(request("max", "gardening", "Что-то", Map.of())));
    }

    @Test
    void requiresDescriptionExceptMeterReading() {
        assertThrows(InvalidRequestException.class,
                () -> validator.validate(request("phone", "plumbing", null, Map.of())));
        Map<String, Object> meta = new HashMap<>();
        meta.put("meter_value", "148");
        assertDoesNotThrow(() -> validator.validate(request("phone", "meter_reading", null, meta)));
    }

    @Test
    void meterReadingRequiresValue() {
        assertThrows(InvalidRequestException.class,
                () -> validator.validate(request("phone", "meter_reading", null, Map.of())));
    }
}
