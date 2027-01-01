package dev.axonia.hub.adapter.out.persistence;

import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import dev.axonia.hub.application.port.out.OwnedSpaces;

/**
 * The count crosses Organizations, so the tenant-discovery pool answers it from V162's {@code owned_space}. The lock is
 * taken on the primary pool, on the connection of the transaction that opens the space.
 */
@Component
class JdbcOwnedSpaces implements OwnedSpaces {

    private final NamedParameterJdbcTemplate jdbc;
    private final JdbcClient discovery;

    JdbcOwnedSpaces(NamedParameterJdbcTemplate jdbc, @Qualifier("tenantDiscoveryJdbcClient") JdbcClient discovery) {
        this.jdbc = jdbc;
        this.discovery = discovery;
    }

    @Override
    public long countOf(String subject) {
        return discovery.sql("SELECT count(DISTINCT organization_id) FROM owned_space WHERE subject = :subject")
                .param("subject", subject).query(Long.class).single();
    }

    @Override
    public void hold(String subject) {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtextextended('owned_spaces:' || :subject, 0))",
                Map.of("subject", subject));
    }
}
