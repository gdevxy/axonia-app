package dev.axonia.hub.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.CompanySpaces;
import dev.axonia.hub.domain.CompanySpace;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class JdbcCompanySpaces implements CompanySpaces {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    @Override
    @Transactional
    public void add(String organizationId, CompanySpace space) {
        jdbc.update("""
                INSERT INTO company_space (organization_id, opened_by_person, invite_links, created_at, updated_at)
                VALUES (:org, :openedByPerson, :inviteLinks, :now, :now)
                """, Map.of("org", organizationId, "openedByPerson", space.openedByPerson(), "inviteLinks",
                space.inviteLinks(), "now", Timestamp.from(clock.instant())));
    }

    @Override
    @Transactional(readOnly = true)
    public CompanySpace of(String organizationId) {
        return jdbc.query("""
                SELECT opened_by_person, invite_links FROM company_space WHERE organization_id = :org
                """, Map.of("org", organizationId),
                (row, number) -> new CompanySpace(row.getBoolean("opened_by_person"), row.getBoolean("invite_links")))
                .stream().findFirst().orElse(CompanySpace.PROVISIONED);
    }

    @Override
    @Transactional
    public void switchInviteLinks(String organizationId, boolean enabled) {
        jdbc.update("""
                INSERT INTO company_space (organization_id, opened_by_person, invite_links, created_at, updated_at)
                VALUES (:org, false, :enabled, :now, :now)
                ON CONFLICT (organization_id) DO UPDATE SET invite_links = :enabled, updated_at = :now
                """, Map.of("org", organizationId, "enabled", enabled, "now", Timestamp.from(clock.instant())));
    }
}
