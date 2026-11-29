package ru.ukai.ukai.notify;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import ru.ukai.ukai.common.Channels;
import ru.ukai.ukai.common.Statuses;
import ru.ukai.ukai.intake.RequestRow;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Обратный путь для уведомлений (ТЗ §6): при смене статуса создаётся
 * исходящее уведомление соответствующему каналу. Голосовой канал не умеет
 * push — это фиксированное ограничение прототипа, помечаем unsupported.
 */
@Service
public class NotificationService {

    private final NamedParameterJdbcTemplate jdbc;
    private final RowMapper<Notification> mapper = (rs, i) -> new Notification(
            rs.getLong("id"),
            rs.getObject("request_id", java.util.UUID.class),
            rs.getString("channel"),
            rs.getString("contact"),
            rs.getString("message"),
            rs.getString("status"),
            rs.getString("detail"),
            rs.getObject("created_at", OffsetDateTime.class));

    public NotificationService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void enqueue(RequestRow request, String newStatus, String comment) {
        String message = "Заявка #" + String.format("%06d", request.getSeq())
                + ": статус изменён на «" + Statuses.displayName(newStatus) + "»"
                + (comment != null && !comment.isBlank() ? " (" + comment + ")" : "");
        String channel = request.getSource();
        // уведомление отправляем в канал-источник заявки
        String status;
        String detail = null;
        if (Channels.PHONE.equals(channel)) {
            status = "unsupported";
            detail = "Голосовой канал не поддерживает push-уведомления в прототипе";
        } else if (request.getResidentContact() == null || request.getResidentContact().isBlank()) {
            status = "failed";
            detail = "Нет контакта жителя для уведомления";
        } else {
            status = "pending";
        }
        String sql = """
                INSERT INTO outbound_notifications (request_id, channel, contact, message, status, detail)
                VALUES (:requestId, :channel, :contact, :message, :status, :detail)
                """;
        jdbc.update(sql, new MapSqlParameterSource()
                .addValue("requestId", request.getId())
                .addValue("channel", channel)
                .addValue("contact", request.getResidentContact())
                .addValue("message", message)
                .addValue("status", status)
                .addValue("detail", detail));
    }

    public List<Notification> pendingForChannel(String channel) {
        String sql = """
                SELECT id, request_id, channel, contact, message, status, detail, created_at
                FROM outbound_notifications WHERE channel = :channel AND status = 'pending'
                ORDER BY created_at ASC LIMIT 50
                """;
        return jdbc.query(sql, new MapSqlParameterSource("channel", channel), mapper);
    }

    public void markSent(long id) {
        jdbc.update("""
                UPDATE outbound_notifications SET status = 'sent', sent_at = now() WHERE id = :id
                """, new MapSqlParameterSource("id", id));
    }

    public void markFailed(long id, String detail) {
        jdbc.update("""
                UPDATE outbound_notifications SET status = 'failed', detail = :detail WHERE id = :id
                """, new MapSqlParameterSource("id", id).addValue("detail", detail));
    }

    public record Notification(long id, java.util.UUID requestId, String channel, String contact,
                               String message, String status, String detail, OffsetDateTime createdAt) {
    }
}
