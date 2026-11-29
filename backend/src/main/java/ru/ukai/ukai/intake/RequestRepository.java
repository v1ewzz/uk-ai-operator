package ru.ukai.ukai.intake;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class RequestRepository {

    private static final String COLUMNS = """
            id, seq, source, status, priority, category, description,
            resident_name, resident_phone, resident_contact, address, apartment,
            transcript, metadata, channel_session_id, assignee, created_at, updated_at
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final RowMapper<RequestRow> mapper = new RequestRowMapper();
    private final RowMapper<StatusHistoryRow> historyMapper = (rs, i) -> new StatusHistoryRow(
            rs.getObject("request_id", UUID.class),
            rs.getString("status"),
            rs.getString("comment"),
            rs.getString("actor"),
            rs.getObject("created_at", OffsetDateTime.class));

    public RequestRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Вставка заявки. Повторная отправка той же заявки (тот же external_request_id)
     * не создаёт дубль — возвращается false (ТЗ §8: защита от дублей).
     */
    public boolean insert(RequestRow row) {
        String sql = """
                INSERT INTO requests (id, source, status, priority, category, description,
                    resident_name, resident_phone, resident_contact, address, apartment,
                    transcript, metadata, channel_session_id, assignee, created_at, updated_at)
                VALUES (:id, :source, :status, :priority, :category, :description,
                    :residentName, :residentPhone, :residentContact, :address, :apartment,
                    :transcript, :metadata, :channelSessionId, :assignee,
                    COALESCE(CAST(:createdAt AS timestamp), now()), now())
                ON CONFLICT (id) DO NOTHING
                """;
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("id", row.getId())
                .addValue("source", row.getSource())
                .addValue("status", row.getStatus())
                .addValue("priority", row.getPriority())
                .addValue("category", row.getCategory())
                .addValue("description", row.getDescription())
                .addValue("residentName", row.getResidentName())
                .addValue("residentPhone", row.getResidentPhone())
                .addValue("residentContact", row.getResidentContact())
                .addValue("address", row.getAddress())
                .addValue("apartment", row.getApartment())
                .addValue("transcript", row.getTranscript())
                .addValue("metadata", row.getMetadata())
                .addValue("channelSessionId", row.getChannelSessionId())
                .addValue("assignee", row.getAssignee())
                .addValue("createdAt", row.getCreatedAt() != null ? Timestamp.from(row.getCreatedAt().toInstant()) : null);
        return jdbc.update(sql, p) > 0;
    }

    public Optional<RequestRow> findById(UUID id) {
        String sql = "SELECT " + COLUMNS + " FROM requests WHERE id = :id";
        return jdbc.query(sql, new MapSqlParameterSource("id", id), mapper).stream().findFirst();
    }

    public Optional<RequestRow> findBySeq(long seq) {
        String sql = "SELECT " + COLUMNS + " FROM requests WHERE seq = :seq";
        return jdbc.query(sql, new MapSqlParameterSource("seq", seq), mapper).stream().findFirst();
    }

    public List<RequestRow> search(RequestFilter filter) {
        MapSqlParameterSource p = new MapSqlParameterSource();
        String where = whereClause(filter, p);
        String sql = "SELECT " + COLUMNS + " FROM requests " + where
                + " ORDER BY created_at DESC, seq DESC LIMIT :limit OFFSET :offset";
        p.addValue("limit", filter.size());
        p.addValue("offset", (long) filter.page() * filter.size());
        return jdbc.query(sql, p, mapper);
    }

    public long count(RequestFilter filter) {
        MapSqlParameterSource p = new MapSqlParameterSource();
        String where = whereClause(filter, p);
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM requests " + where, p, Long.class);
        return total != null ? total : 0;
    }

    public void updateStatus(UUID id, String status, String assignee) {
        String sql = """
                UPDATE requests SET status = :status,
                    assignee = COALESCE(:assignee, assignee), updated_at = now()
                WHERE id = :id
                """;
        jdbc.update(sql, new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("status", status)
                .addValue("assignee", assignee));
    }

    public void addHistory(UUID requestId, String status, String comment, String actor) {
        String sql = """
                INSERT INTO request_status_history (request_id, status, comment, actor)
                VALUES (:requestId, :status, :comment, :actor)
                """;
        jdbc.update(sql, new MapSqlParameterSource()
                .addValue("requestId", requestId)
                .addValue("status", status)
                .addValue("comment", comment)
                .addValue("actor", actor));
    }

    public List<StatusHistoryRow> history(UUID requestId) {
        String sql = """
                SELECT request_id, status, comment, actor, created_at
                FROM request_status_history WHERE request_id = :id ORDER BY created_at ASC, id ASC
                """;
        return jdbc.query(sql, new MapSqlParameterSource("id", requestId), historyMapper);
    }

    private String whereClause(RequestFilter f, MapSqlParameterSource p) {
        StringBuilder w = new StringBuilder();
        if (f.source() != null && !f.source().isBlank()) {
            w.append(" AND source = :source");
            p.addValue("source", f.source());
        }
        if (f.status() != null && !f.status().isBlank()) {
            w.append(" AND status = :status");
            p.addValue("status", f.status());
        }
        if (f.category() != null && !f.category().isBlank()) {
            w.append(" AND category = :category");
            p.addValue("category", f.category());
        }
        if (f.from() != null) {
            w.append(" AND created_at >= :from");
            p.addValue("from", Timestamp.from(f.from().toInstant()));
        }
        if (f.to() != null) {
            w.append(" AND created_at < :to");
            p.addValue("to", Timestamp.from(f.to().toInstant()));
        }
        if (f.q() != null && !f.q().isBlank()) {
            String like = "%" + f.q().toLowerCase() + "%";
            w.append(" AND (LOWER(COALESCE(address, '')) LIKE :q OR LOWER(COALESCE(description, '')) LIKE :q"
                    + " OR LOWER(COALESCE(resident_name, '')) LIKE :q OR LOWER(COALESCE(resident_phone, '')) LIKE :q)");
            p.addValue("q", like);
            // поиск по номеру заявки
            try {
                long seq = Long.parseLong(f.q().replaceFirst("#", "").trim());
                w.append(" OR seq = :seq");
                p.addValue("seq", seq);
            } catch (NumberFormatException ignored) {
                // не номер — поиск только по тексту
            }
        }
        if (w.isEmpty()) {
            return "";
        }
        return "WHERE " + w.substring(5);
    }

    /** Фильтры журнала заявок. */
    public record RequestFilter(String source, String status, String category, String q,
                                OffsetDateTime from, OffsetDateTime to, int page, int size) {
    }

    private static class RequestRowMapper implements RowMapper<RequestRow> {

        @Override
        public RequestRow mapRow(ResultSet rs, int rowNum) throws SQLException {
            RequestRow r = new RequestRow();
            r.setId(rs.getObject("id", UUID.class));
            r.setSeq(rs.getLong("seq"));
            r.setSource(rs.getString("source"));
            r.setStatus(rs.getString("status"));
            r.setPriority(rs.getString("priority"));
            r.setCategory(rs.getString("category"));
            r.setDescription(rs.getString("description"));
            r.setResidentName(rs.getString("resident_name"));
            r.setResidentPhone(rs.getString("resident_phone"));
            r.setResidentContact(rs.getString("resident_contact"));
            r.setAddress(rs.getString("address"));
            r.setApartment(rs.getString("apartment"));
            r.setTranscript(rs.getString("transcript"));
            r.setMetadata(rs.getString("metadata"));
            r.setChannelSessionId(rs.getString("channel_session_id"));
            r.setAssignee(rs.getString("assignee"));
            r.setCreatedAt(rs.getObject("created_at", OffsetDateTime.class));
            r.setUpdatedAt(rs.getObject("updated_at", OffsetDateTime.class));
            return r;
        }
    }
}
