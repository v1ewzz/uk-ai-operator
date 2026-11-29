package ru.ukai.ukai.routing;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class RoutingRepository {

    private final NamedParameterJdbcTemplate jdbc;
    private final RowMapper<RoutingRuleRow> mapper = (rs, i) -> {
        RoutingRuleRow r = new RoutingRuleRow();
        r.setId(rs.getLong("id"));
        r.setSource(rs.getString("source"));
        r.setDestination(rs.getString("destination"));
        r.setEnabled(rs.getBoolean("enabled"));
        r.setFieldMapping(rs.getString("field_mapping"));
        r.setUpdatedAt(rs.getObject("updated_at", OffsetDateTime.class));
        return r;
    };

    public RoutingRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<RoutingRuleRow> findAll() {
        return jdbc.query("SELECT id, source, destination, enabled, field_mapping, updated_at "
                + "FROM routing_rules ORDER BY id", mapper);
    }

    public Optional<RoutingRuleRow> findBySource(String source) {
        String sql = "SELECT id, source, destination, enabled, field_mapping, updated_at "
                + "FROM routing_rules WHERE source = :source";
        return jdbc.query(sql, new MapSqlParameterSource("source", source), mapper).stream().findFirst();
    }

    public void update(RoutingRuleRow rule) {
        String sql = """
                UPDATE routing_rules SET destination = :destination, enabled = :enabled,
                    field_mapping = :fieldMapping, updated_at = now()
                WHERE source = :source
                """;
        jdbc.update(sql, new MapSqlParameterSource()
                .addValue("destination", rule.getDestination())
                .addValue("enabled", rule.isEnabled())
                .addValue("fieldMapping", rule.getFieldMapping())
                .addValue("source", rule.getSource()));
    }
}
