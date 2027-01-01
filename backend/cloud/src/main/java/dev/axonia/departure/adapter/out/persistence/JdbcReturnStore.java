package dev.axonia.departure.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.departure.application.port.out.ReturnStore;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class JdbcReturnStore implements ReturnStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    @Override
    @Transactional
    public void record(String organizationId, String subject) {

        jdbc.update("""
                INSERT INTO organization_return (organization_id, subject, returned_at) VALUES (:org, :subject, :now)
                ON CONFLICT (organization_id, subject) DO NOTHING
                """, Map.of("org", organizationId, "subject", subject, "now", Timestamp.from(clock.instant())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> pendingIn(String organizationId) {

        return jdbc.queryForList(
                "SELECT subject FROM organization_return WHERE organization_id = :org ORDER BY returned_at, subject",
                Map.of("org", organizationId), String.class);
    }

    @Override
    @Transactional
    public void settled(String organizationId, String subject) {

        jdbc.update("""
                DELETE FROM organization_return WHERE organization_id = :org AND subject IN (
                    SELECT subject FROM organization_return WHERE organization_id = :org AND subject = :subject
                    FOR UPDATE SKIP LOCKED)
                """, Map.of("org", organizationId, "subject", subject));
    }
}
