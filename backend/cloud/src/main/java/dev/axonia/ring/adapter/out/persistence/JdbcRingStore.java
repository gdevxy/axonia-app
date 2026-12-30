package dev.axonia.ring.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.ring.application.port.out.RingStore;
import dev.axonia.ring.domain.Ring;
import lombok.RequiredArgsConstructor;

/** {@code person_ring} over JDBC. An upsert, so two tabs choosing at once never meet a duplicate key. */
@Component
@RequiredArgsConstructor
public class JdbcRingStore implements RingStore {

    private final NamedParameterJdbcTemplate jdbc;

    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Ring> wornBy(Collection<String> subjects) {

        return jdbc
                .query("SELECT subject, ring FROM person_ring WHERE subject IN (:subjects)",
                        Map.of("subjects", subjects),
                        (rs, rowNum) -> Map.entry(rs.getString("subject"), Ring.valueOf(rs.getString("ring"))))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    @Transactional
    public void put(String subject, Ring ring) {

        jdbc.update("""
                INSERT INTO person_ring (subject, ring, created_at, updated_at)
                VALUES (:subject, :ring, :now, :now)
                ON CONFLICT (subject) DO UPDATE SET ring = EXCLUDED.ring, updated_at = EXCLUDED.updated_at
                """, Map.of("subject", subject, "ring", ring.name(), "now", Timestamp.from(clock.instant())));
    }

    @Override
    @Transactional
    public void remove(String subject) {

        jdbc.update("DELETE FROM person_ring WHERE subject = :subject", Map.of("subject", subject));
    }
}
