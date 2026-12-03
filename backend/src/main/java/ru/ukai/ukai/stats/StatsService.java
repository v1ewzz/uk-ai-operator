package ru.ukai.ukai.stats;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import ru.ukai.ukai.common.Channels;
import ru.ukai.ukai.common.Statuses;
import ru.ukai.ukai.config.AppProperties;
import ru.ukai.ukai.routing.RoutingService;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Обзор для экрана «Главная»: каналы, распределение, статусы. */
@Service
public class StatsService {

    private final NamedParameterJdbcTemplate jdbc;
    private final RoutingService routing;
    private final AppProperties props;

    public StatsService(NamedParameterJdbcTemplate jdbc, RoutingService routing, AppProperties props) {
        this.jdbc = jdbc;
        this.routing = routing;
        this.props = props;
    }

    public Overview overview(int days) {
        OffsetDateTime from = OffsetDateTime.now().minusDays(days);
        OffsetDateTime prevFrom = from.minusDays(days);

        List<SourceCount> bySource = new ArrayList<>();
        String sql = """
                SELECT source, COUNT(*) AS cnt FROM requests
                WHERE created_at >= :from GROUP BY source ORDER BY cnt DESC
                """;
        jdbc.query(sql, new MapSqlParameterSource("from", from), (rs, i) -> {
            String source = rs.getString("source");
            bySource.add(new SourceCount(source, Channels.displayName(source), rs.getLong("cnt"), 0));
            return source;
        });
        for (SourceCount s : bySource) {
            Long prev = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM requests WHERE source = :source AND created_at >= :from AND created_at < :to
                            """, new MapSqlParameterSource()
                    .addValue("source", s.getSource())
                    .addValue("from", prevFrom)
                    .addValue("to", from), Long.class);
            long prevCount = prev != null ? prev : 0;
            s.setDeltaPercent(prevCount == 0 ? 100.0 : (s.getCount() - prevCount) * 100.0 / prevCount);
        }

        List<StatusCount> byStatus = new ArrayList<>();
        jdbc.query("""
                        SELECT status, COUNT(*) AS cnt FROM requests WHERE created_at >= :from GROUP BY status
                        """, new MapSqlParameterSource("from", from), (rs, i) -> {
            String status = rs.getString("status");
            byStatus.add(new StatusCount(status, Statuses.displayName(status), rs.getLong("cnt")));
            return status;
        });

        List<ChannelStatus> channels = routing.listRules().stream()
                .map(rule -> new ChannelStatus(rule.getSource(), Channels.displayName(rule.getSource()),
                        rule.isEnabled(), rule.getDestination(),
                        rule.isEnabled() ? "Подключен" : "Не подключен"))
                .toList();

        long total = bySource.stream().mapToLong(SourceCount::getCount).sum();
        return new Overview(total, bySource, byStatus, channels,
                modeLabel("max", props.max().mode()),
                modeLabel("llm", props.llm().provider()),
                modeLabel("speech", props.speech().provider()));
    }

    /** Человекочитаемые подписи режимов вместо служебных mock/api на главном экране. */
    private static String modeLabel(String kind, String value) {
        String v = value == null ? "" : value.toLowerCase();
        return switch (kind) {
            case "max" -> "api".equals(v) ? "MAX Bot API" : "Симулятор (демо)";
            case "llm" -> switch (v) {
                case "gigachat" -> "GigaChat";
                case "yandexgpt" -> "YandexGPT";
                default -> "Демо-эвристики";
            };
            case "speech" -> "salutespeech".equals(v) ? "SaluteSpeech" : "Демо (субтитры)";
            default -> value;
        };
    }

    public record Overview(long total, List<SourceCount> bySource, List<StatusCount> byStatus,
                           List<ChannelStatus> channels, String maxMode, String llmProvider,
                           String speechProvider) {
    }

    public static class SourceCount {
        private final String source;
        private final String label;
        private final long count;
        private double deltaPercent;

        public SourceCount(String source, String label, long count, double deltaPercent) {
            this.source = source;
            this.label = label;
            this.count = count;
            this.deltaPercent = deltaPercent;
        }

        public String getSource() {
            return source;
        }

        public String getLabel() {
            return label;
        }

        public long getCount() {
            return count;
        }

        public double getDeltaPercent() {
            return deltaPercent;
        }

        public void setDeltaPercent(double deltaPercent) {
            this.deltaPercent = deltaPercent;
        }
    }

    public record StatusCount(String status, String label, long count) {
    }

    public record ChannelStatus(String source, String label, boolean enabled,
                                String destination, String statusText) {
    }
}
