package dev.axonia.hub.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ContextConfiguration;

import dev.axonia.AxoniaApplication;
import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V162 has run before these rows exist, so each test replays the part of it that reaches Organizations already there.
 */
@ContextConfiguration(classes = AxoniaApplication.class, inheritLocations = false)
class CompanySpaceMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud/V162__company_space.sql";
    private static final String BACKFILL = "-- Owners founded before invite:write existed";
    private static final Timestamp SEEDED_AT = Timestamp.from(Instant.parse("2026-12-30T09:00:00Z"));
    private static final String INVITE_WRITE = "invite:write";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void existingOwnersMayInvite() throws IOException {

        // given
        organization("migration-company", "ENTERPRISE");
        role("migration-company", "owner", true);
        role("migration-company", "admin", true);
        role("migration-company", "custom", false);

        // when
        replayBackfill();
        replayBackfill();

        // then
        assertThat(rolesHolding("migration-company")).containsExactly("owner");
    }

    @Test
    void aCommunityOwnerGainsNothing() throws IOException {

        // given
        organization("migration-hub", "HUB");
        role("migration-hub", "owner", true);

        // when
        replayBackfill();

        // then
        assertThat(rolesHolding("migration-hub")).isEmpty();
    }

    @Test
    void anExistingCompanyHasNoRowAndNoLinks() throws IOException {

        // given
        organization("migration-company", "ENTERPRISE");

        // when
        replayBackfill();

        // then
        assertThat(count("SELECT count(*) FROM company_space WHERE organization_id = 'migration-company'")).isZero();
        assertThat(count("SELECT count(*) FROM community_invite WHERE organization_id = 'migration-company'")).isZero();
    }

    private void organization(String id, String kind) {

        jdbc.update("""
                INSERT INTO organization (id, name, kind, created_at, updated_at)
                VALUES (:id, 'Northwind', :kind, :at, :at)
                """, Map.of("id", id, "kind", kind, "at", SEEDED_AT));
    }

    private void role(String organizationId, String slug, boolean system) {

        jdbc.update("""
                INSERT INTO role (organization_id, name, description, system, slug, created_at, updated_at, version)
                VALUES (:org, :slug, '', :system, :slug, :at, :at, 0)
                """, Map.of("org", organizationId, "slug", slug, "system", system, "at", SEEDED_AT));
    }

    private List<String> rolesHolding(String organizationId) {

        return jdbc.queryForList("""
                SELECT r.slug FROM role r JOIN role_permission p ON p.role_id = r.id
                WHERE r.organization_id = :org AND p.permission = :permission
                """, Map.of("org", organizationId, "permission", INVITE_WRITE), String.class);
    }

    private Integer count(String sql) {

        return jdbc.queryForObject(sql, Map.of(), Integer.class);
    }

    private void replayBackfill() throws IOException {

        var script = new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8);
        jdbc.getJdbcTemplate().execute(script.substring(script.indexOf(BACKFILL)));
    }
}
