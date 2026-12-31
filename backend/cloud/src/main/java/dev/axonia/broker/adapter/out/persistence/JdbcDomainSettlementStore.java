package dev.axonia.broker.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.DomainSettlementStore;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class JdbcDomainSettlementStore implements DomainSettlementStore {

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    @Override
    @Transactional
    public void due(String organizationId, Collection<String> domains) {
        domains.forEach(domain -> insert(organizationId, domain, null));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<UUID> dueAfterAConnectionWrite(String organizationId, Collection<String> domains,
            Collection<String> aliases) {

        return Stream.concat(domains.stream().map(domain -> insert(organizationId, domain, null)),
                aliases.stream().map(alias -> insert(organizationId, null, alias))).toList();
    }

    private UUID insert(String organizationId, String domain, String alias) {

        var id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO email_domain_settlement (id, organization_id, domain, provider_alias, due_at)
                VALUES (:id, :org, :domain, :alias, :now)
                """, new MapSqlParameterSource("id", id).addValue("org", organizationId).addValue("domain", domain)
                .addValue("alias", alias).addValue("now", Timestamp.from(clock.instant())));
        return id;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Due> dueIn(String organizationId) {

        return jdbc.query("""
                SELECT id, domain, provider_alias FROM email_domain_settlement
                 WHERE organization_id = :org ORDER BY due_at
                """, Map.of("org", organizationId), (row, number) -> new Due(row.getObject("id", UUID.class),
                row.getString("domain"), row.getString("provider_alias")));
    }

    @Override
    @Transactional
    public void settled(Collection<UUID> ids) {

        if (!ids.isEmpty()) {
            jdbc.update("DELETE FROM email_domain_settlement WHERE id IN (:ids)", Map.of("ids", ids));
        }
    }
}
