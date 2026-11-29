package ru.ukai.ukai.delivery;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class DeliveryRepository {

    private static final String COLUMNS = """
            id, request_id, destination, status, error_text, attempts,
            created_at, last_attempt_at, updated_at
            """;

    private static final String SELECT_WITH_REQUEST = """
            SELECT d.id, d.request_id, d.destination, d.status, d.error_text, d.attempts,
                   d.created_at, d.last_attempt_at, d.updated_at,
                   r.seq AS request_seq, r.source AS request_source, r.address AS request_address
            FROM deliveries d LEFT JOIN requests r ON r.id = d.request_id
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final org.springframework.jdbc.core.JdbcTemplate plainJdbc;
    private final RowMapper<DeliveryRow> mapper = (rs, i) -> {
        DeliveryRow d = new DeliveryRow();
        d.setId(rs.getLong("id"));
        d.setRequestId(rs.getObject("request_id", UUID.class));
        d.setRequestSeq(rs.getLong("request_seq"));
        d.setRequestSource(rs.getString("request_source"));
        d.setRequestAddress(rs.getString("request_address"));
        d.setDestination(rs.getString("destination"));
        d.setStatus(rs.getString("status"));
        d.setErrorText(rs.getString("error_text"));
        d.setAttempts(rs.getInt("attempts"));
        d.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
        d.setLastAttemptAt(rs.getObject("last_attempt_at", OffsetDateTime.class));
        d.setUpdatedAt(rs.getObject("updated_at", OffsetDateTime.class));
        return d;
    };

    public DeliveryRepository(NamedParameterJdbcTemplate jdbc,
                              org.springframework.jdbc.core.JdbcTemplate plainJdbc) {
        this.jdbc = jdbc;
        this.plainJdbc = plainJdbc;
    }

    public long insert(UUID requestId, String destination) {
        KeyHolder keys = new GeneratedKeyHolder();
        plainJdbc.update((Connection con) -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO deliveries (request_id, destination, status) VALUES (?, ?, 'pending')",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setObject(1, requestId);
            ps.setString(2, destination);
            return ps;
        }, keys);
        Number id = (Number) keys.getKeys().values().iterator().next();
        return id.longValue();
    }

    public void updateStatus(long id, String status, String errorText, int attempts) {
        String sql = """
                UPDATE deliveries SET status = :status, error_text = :errorText, attempts = :attempts,
                    last_attempt_at = COALESCE(last_attempt_at, now()), updated_at = now()
                WHERE id = :id
                """;
        jdbc.update(sql, new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("status", status)
                .addValue("errorText", errorText)
                .addValue("attempts", attempts));
    }

    public Optional<DeliveryRow> findById(long id) {
        return jdbc.query(SELECT_WITH_REQUEST + " WHERE d.id = :id",
                        new MapSqlParameterSource("id", id), mapper).stream().findFirst();
    }

    public List<DeliveryRow> search(String status, int page, int size) {
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("limit", size)
                .addValue("offset", (long) page * size);
        String where = "";
        if (status != null && !status.isBlank()) {
            where = " WHERE d.status = :status";
            p.addValue("status", status);
        }
        return jdbc.query(SELECT_WITH_REQUEST + where
                + " ORDER BY d.created_at DESC, d.id DESC LIMIT :limit OFFSET :offset", p, mapper);
    }

    public long count(String status) {
        MapSqlParameterSource p = new MapSqlParameterSource();
        String where = "";
        if (status != null && !status.isBlank()) {
            where = " WHERE status = :status";
            p.addValue("status", status);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM deliveries" + where, p, Long.class);
        return total != null ? total : 0;
    }

    /** Сбойные доставки, которые можно повторить автоматически. */
    public List<DeliveryRow> failedForRetry(int maxAttempts, int minutesBackoff) {
        Timestamp threshold = Timestamp.from(Instant.now().minusSeconds(minutesBackoff * 60L));
        return jdbc.query("""
                        %s WHERE d.status = 'error' AND d.attempts < :maxAttempts AND d.last_attempt_at < :threshold
                        ORDER BY d.created_at ASC LIMIT 20
                        """.formatted(SELECT_WITH_REQUEST),
                new MapSqlParameterSource()
                        .addValue("maxAttempts", maxAttempts)
                        .addValue("threshold", threshold), mapper);
    }

}
