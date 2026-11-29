package ru.ukai.ukai.routing;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;

/** Правило маршрутизации: канал → место назначения + маппинг полей. */
public class RoutingRuleRow {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private long id;
    private String source;
    private String destination;
    private boolean enabled;
    private String fieldMapping;
    private OffsetDateTime updatedAt;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getFieldMapping() {
        return fieldMapping;
    }

    public void setFieldMapping(String fieldMapping) {
        this.fieldMapping = fieldMapping;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public FieldMapping parsedMapping() {
        if (fieldMapping == null || fieldMapping.isBlank()) {
            return new FieldMapping(java.util.List.of());
        }
        try {
            return MAPPER.readValue(fieldMapping, FieldMapping.class);
        } catch (Exception e) {
            return new FieldMapping(java.util.List.of());
        }
    }
}
