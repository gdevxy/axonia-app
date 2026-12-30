package dev.axonia.broker.adapter.out.persistence;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import dev.axonia.broker.application.port.out.OrganizationRoutingLock;
import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class OrganizationRoutingLockImpl implements OrganizationRoutingLock {

    private static final String LOCK_SQL = """
            SELECT pg_advisory_xact_lock(hashtextextended('sso_routing:' || :org, 0))
            """;

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public void lock(String organizationId) {

        jdbc.queryForList(LOCK_SQL, new MapSqlParameterSource("org", organizationId));
    }
}
