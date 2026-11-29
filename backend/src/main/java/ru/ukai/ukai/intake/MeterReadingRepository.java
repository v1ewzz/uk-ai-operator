package ru.ukai.ukai.intake;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Map;

/** Показания приборов учёта, принятые каналами (необязательная функция ТЗ). */
@Repository
public class MeterReadingRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public MeterReadingRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public void insertFromMetadata(RequestRow request) {
        Map<String, Object> meta = parse(request.getMetadata());
        Object value = meta.get("meter_value");
        if (value == null) {
            return;
        }
        String sql = """
                INSERT INTO meter_readings (request_id, source, address, apartment, meter_type, value, unit, reading_date)
                VALUES (:requestId, :source, :address, :apartment, :meterType, :value, :unit, CURRENT_DATE)
                """;
        jdbc.update(sql, new MapSqlParameterSource()
                .addValue("requestId", request.getId())
                .addValue("source", request.getSource())
                .addValue("address", request.getAddress())
                .addValue("apartment", request.getApartment())
                .addValue("meterType", String.valueOf(meta.getOrDefault("meter_type", "unknown")))
                .addValue("value", toNumber(value))
                .addValue("unit", String.valueOf(meta.getOrDefault("meter_unit", ""))));
    }

    private Number toNumber(Object value) {
        try {
            return Double.parseDouble(String.valueOf(value).replace(",", "."));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Map<String, Object> parse(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (Exception e) {
            return Map.of();
        }
    }
}
