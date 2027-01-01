package dev.axonia.media.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.media.application.port.out.StoredMediaRemovalStore;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JdbcStoredMediaRemovalStore implements StoredMediaRemovalStore {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional
    public void add(String organizationId, Collection<String> keys, Instant requestedAt) {

        var rows = keys.stream().map(key -> new MapSqlParameterSource().addValue("key", key)
                .addValue("org", organizationId).addValue("requestedAt", Timestamp.from(requestedAt)))
                .toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate("""
                INSERT INTO stored_media_removal (media_key, organization_id, requested_at)
                VALUES (:key, :org, :requestedAt) ON CONFLICT (media_key) DO NOTHING
                """, rows);
    }

    @Override
    @Transactional
    public void remove(String key) {

        jdbc.update("DELETE FROM stored_media_removal WHERE media_key = :key", new MapSqlParameterSource("key", key));
    }
}
