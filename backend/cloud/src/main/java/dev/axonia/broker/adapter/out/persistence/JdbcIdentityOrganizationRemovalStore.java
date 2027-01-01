package dev.axonia.broker.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.IdentityOrganizationRemovalStore;

/** What is due crosses Organizations, so the tenant-discovery pool answers it, and it reads ids and dates alone. */
@Component
class JdbcIdentityOrganizationRemovalStore implements IdentityOrganizationRemovalStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcClient discovery;

    JdbcIdentityOrganizationRemovalStore(NamedParameterJdbcTemplate jdbc,
            @Qualifier("tenantDiscoveryJdbcClient") JdbcClient discovery) {
        this.jdbc = jdbc;
        this.discovery = discovery;
    }

    @Override
    @Transactional
    public void add(String organizationId, Instant dueAt) {
        jdbc.update("INSERT INTO identity_organization_removal (organization_id, due_at) VALUES (:org, :dueAt)",
                Map.of("org", organizationId, "dueAt", Timestamp.from(dueAt)));
    }

    @Override
    @Transactional
    public boolean removeUnlessBegun(String organizationId) {
        return jdbc.update(
                "DELETE FROM identity_organization_removal WHERE organization_id = :org AND begun_at IS NULL",
                Map.of("org", organizationId)) == 1;
    }

    @Override
    @Transactional
    public boolean begin(String organizationId, Instant at) {
        return jdbc.update("""
                UPDATE identity_organization_removal SET begun_at = coalesce(begun_at, :at)
                 WHERE organization_id = :org
                """, Map.of("org", organizationId, "at", Timestamp.from(at))) == 1;
    }

    @Override
    @Transactional
    public void remove(String organizationId) {
        jdbc.update("DELETE FROM identity_organization_removal WHERE organization_id = :org",
                Map.of("org", organizationId));
    }

    @Override
    public List<String> dueBy(Instant now) {
        return discovery.sql("""
                SELECT organization_id FROM identity_organization_removal
                 WHERE due_at <= :now ORDER BY due_at, organization_id
                """).param("now", Timestamp.from(now)).query(String.class).list();
    }
}
