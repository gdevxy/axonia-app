package dev.axonia.events.adapter.out.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.events.api.HeldSessions;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class HeldSessionReader implements HeldSessions {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> earliestHeldAt(String organizationId, Collection<Long> sessionIds) {

        if (sessionIds.isEmpty()) {
            return Optional.empty();
        }
        var earliest = jdbc.queryForObject("""
                SELECT min(scheduled_at)
                FROM community_session
                WHERE organization_id = :org AND id IN (:ids) AND status = 'HELD'
                """, new MapSqlParameterSource("org", organizationId).addValue("ids", sessionIds),
                OffsetDateTime.class);
        return Optional.ofNullable(earliest).map(OffsetDateTime::toInstant);
    }
}
