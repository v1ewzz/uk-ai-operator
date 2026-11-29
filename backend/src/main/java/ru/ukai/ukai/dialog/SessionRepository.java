package ru.ukai.ukai.dialog;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Хранение состояния диалогов каналов (channel_sessions). */
@Repository
public class SessionRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public SessionRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public Optional<SessionState> find(String sessionId) {
        String sql = "SELECT state FROM channel_sessions WHERE id = :id";
        return jdbc.query(sql, new MapSqlParameterSource("id", sessionId), (rs, i) -> rs.getString("state"))
                .stream().findFirst().map(this::deserialize);
    }

    public void save(String sessionId, String channel, String contact, String residentName,
                     SessionState state) {
        String sql = """
                INSERT INTO channel_sessions (id, channel, contact, resident_name, state)
                VALUES (:id, :channel, :contact, :residentName, :state)
                ON CONFLICT (id) DO UPDATE
                    SET channel = :channel, contact = :contact, resident_name = :residentName,
                        state = :state, updated_at = now()
                """;
        jdbc.update(sql, new MapSqlParameterSource()
                .addValue("id", sessionId)
                .addValue("channel", channel)
                .addValue("contact", contact)
                .addValue("residentName", residentName)
                .addValue("state", serialize(state)));
    }

    public void delete(String sessionId) {
        jdbc.update("DELETE FROM channel_sessions WHERE id = :id", new MapSqlParameterSource("id", sessionId));
    }

    private String serialize(SessionState state) {
        try {
            return objectMapper.writeValueAsString(state);
        } catch (Exception e) {
            return "{}";
        }
    }

    private SessionState deserialize(String json) {
        try {
            return objectMapper.readValue(json, SessionState.class);
        } catch (Exception e) {
            return new SessionState();
        }
    }
}
