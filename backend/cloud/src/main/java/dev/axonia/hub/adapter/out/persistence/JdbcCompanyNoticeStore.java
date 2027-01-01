package dev.axonia.hub.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.CompanyNoticeStore;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class JdbcCompanyNoticeStore implements CompanyNoticeStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    @Override
    @Transactional
    public void add(String organizationId, Collection<String> subjects, String communityName) {
        var now = Timestamp.from(clock.instant());
        var rows = subjects.stream()
                .map(subject -> new MapSqlParameterSource(
                        Map.of("org", organizationId, "subject", subject, "communityName", communityName, "now", now)))
                .toArray(SqlParameterSource[]::new);
        jdbc.batchUpdate("""
                INSERT INTO company_space_notice (organization_id, subject, community_name, created_at)
                VALUES (:org, :subject, :communityName, :now)
                """, rows);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> communityNameFor(String organizationId, String subject) {
        return jdbc.queryForList("""
                SELECT community_name FROM company_space_notice WHERE organization_id = :org AND subject = :subject
                """, Map.of("org", organizationId, "subject", subject), String.class).stream().findFirst();
    }

    @Override
    @Transactional
    public void remove(String organizationId, String subject) {
        jdbc.update("DELETE FROM company_space_notice WHERE organization_id = :org AND subject = :subject",
                Map.of("org", organizationId, "subject", subject));
    }
}
