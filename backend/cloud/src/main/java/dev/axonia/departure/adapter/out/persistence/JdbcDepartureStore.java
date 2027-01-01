package dev.axonia.departure.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.domain.DepartureReason;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class JdbcDepartureStore implements DepartureStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public Optional<DepartureReason> reasonOf(String organizationId, String subject) {

        return jdbc
                .queryForList(
                        "SELECT reason FROM organization_departure WHERE organization_id = :org AND subject = :subject",
                        Map.of("org", organizationId, "subject", subject), String.class)
                .stream().map(DepartureReason::valueOf).findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> organizationsDepartedBy(String subject) {

        return jdbc.queryForList(
                "SELECT organization_id FROM organization_departure WHERE subject = :subject ORDER BY organization_id",
                Map.of("subject", subject), String.class);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<String> subjectsOutOf(String organizationId) {

        return Set.copyOf(jdbc.queryForList("SELECT subject FROM organization_departure WHERE organization_id = :org",
                Map.of("org", organizationId), String.class));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<String> subjectsSwitchedOffIn(String organizationId) {

        return Set.copyOf(jdbc.queryForList(
                "SELECT subject FROM organization_departure WHERE organization_id = :org AND reason = 'DIRECTORY'",
                Map.of("org", organizationId), String.class));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSwitchedOffByDirectory(String organizationId, String subject) {

        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM organization_departure WHERE organization_id = :org
                    AND subject = :subject AND (reason = 'DIRECTORY' OR directory_off))
                """, Map.of("org", organizationId, "subject", subject), Boolean.class));
    }

    @Override
    @Transactional
    public void noteDirectory(String organizationId, String subject, boolean switchedOff) {

        jdbc.update(
                "UPDATE organization_departure SET directory_off = :off WHERE organization_id = :org "
                        + "AND subject = :subject",
                Map.of("org", organizationId, "subject", subject, "off", switchedOff));
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> pendingAtIdentityProvider(String organizationId) {

        return jdbc.queryForList(
                "SELECT subject FROM organization_departure WHERE organization_id = :org "
                        + "AND identity_pending ORDER BY departed_at, subject",
                Map.of("org", organizationId), String.class);
    }

    @Override
    @Transactional
    public void identityProviderTold(String organizationId, String subject) {

        jdbc.update("""
                UPDATE organization_departure SET identity_pending = false WHERE organization_id = :org AND subject IN (
                    SELECT subject FROM organization_departure WHERE organization_id = :org AND subject = :subject
                    FOR UPDATE SKIP LOCKED)
                """, Map.of("org", organizationId, "subject", subject));
    }

    @Override
    @Transactional
    public void forget(String organizationId, String subject) {

        jdbc.update("""
                DELETE FROM organization_departure WHERE organization_id = :org AND subject IN (
                    SELECT subject FROM organization_departure WHERE organization_id = :org AND subject = :subject
                        AND reason <> 'DIRECTORY' FOR UPDATE SKIP LOCKED)
                """, Map.of("org", organizationId, "subject", subject));
    }

    @Override
    @Transactional
    public void record(String organizationId, String subject, DepartureReason reason) {

        jdbc.update("""
                INSERT INTO organization_departure (organization_id, subject, reason, departed_at)
                VALUES (:org, :subject, :reason, :now)
                ON CONFLICT (organization_id, subject) DO UPDATE SET reason = EXCLUDED.reason,
                    departed_at = EXCLUDED.departed_at, identity_pending = true,
                    directory_off = organization_departure.directory_off OR organization_departure.reason = 'DIRECTORY'
                """, Map.of("org", organizationId, "subject", subject, "reason", reason.name(), "now",
                Timestamp.from(clock.instant())));
        jdbc.update("DELETE FROM organization_return WHERE organization_id = :org AND subject = :subject",
                Map.of("org", organizationId, "subject", subject));
    }

    @Override
    @Transactional
    public boolean clear(String organizationId, String subject) {

        return jdbc.update("DELETE FROM organization_departure WHERE organization_id = :org AND subject = :subject",
                Map.of("org", organizationId, "subject", subject)) > 0;
    }
}
