package dev.axonia.access.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies V37 against the one failure this whole change could have shipped silently. A system role's permissions are
 * MATERIALIZED ROWS, written once by {@code AccessSeeder} at the organization's creation from the {@code Permission}
 * catalog as it stood that day, and never revisited when the catalog grows. So adding {@code communication:write} to
 * the catalog reaches nobody who already exists - and the organization-wide mail kill switch moves off
 * {@code organization:write} in this same change, which without this backfill would quietly strip it from every current
 * Owner and from every custom role a tenant built to hold it. Nothing would have failed anywhere: the switch would
 * simply have started answering 403 to the people who had always been allowed to use it.
 *
 * <p>
 * The backfill is behaviour-preserving by construction - exactly the roles that can silence mail today can silence it
 * tomorrow - so the tests below are about that equivalence rather than about any particular role: whoever held
 * {@code organization:write} gains it, whoever did not stays as they were.
 *
 * <p>
 * Flyway has already run V37 at container start, against a role table that did not yet hold this fixture's rows, so
 * each test seeds its own pre-fix-shaped role and then replays the real migration script off the classpath. Replaying
 * it twice is the idempotency proof: {@code ON CONFLICT DO NOTHING} is what a second run over an already-repaired row
 * hits.
 */
class CommunicationWritePermissionBackfillMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V37__communication_write_permission.sql";
    private static final String ORGANIZATION_WRITE = "organization:write";
    private static final String COMMUNICATION_WRITE = "communication:write";
    private static final Instant SEEDED_AT = Instant.parse("2026-08-06T09:00:00Z");

    @Autowired
    private RoleRepository roles;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void everyRoleThatCouldSilenceMailBeforeCanStillSilenceItAfter() throws IOException {

        seedOrganization("comm-backfill-enterprise", "ENTERPRISE");
        var owner = seedRole("comm-backfill-enterprise", "Owner", ORGANIZATION_WRITE, "sso:read");
        var custom = seedRole("comm-backfill-enterprise", "Workspace admin", ORGANIZATION_WRITE);

        runMigration();

        assertThat(permissionsOf(owner)).containsExactlyInAnyOrder(ORGANIZATION_WRITE, "sso:read", COMMUNICATION_WRITE);
        assertThat(permissionsOf(custom)).containsExactlyInAnyOrder(ORGANIZATION_WRITE, COMMUNICATION_WRITE);
    }

    /**
     * The kill switch it absorbs governs hub mail too, so unlike V19's enterprise-only export backfill this one is
     * deliberately blind to the organization's kind. A hub Owner that could silence its own mail yesterday must still
     * be able to.
     */
    @Test
    void aHubRoleGainsItJustAsAnEnterpriseRoleDoes() throws IOException {

        seedOrganization("comm-backfill-hub", "HUB");
        var owner = seedRole("comm-backfill-hub", "Owner", ORGANIZATION_WRITE);

        runMigration();

        assertThat(permissionsOf(owner)).containsExactlyInAnyOrder(ORGANIZATION_WRITE, COMMUNICATION_WRITE);
    }

    /** Nobody gains anything they did not already have: the backfill grants only where the old right was held. */
    @Test
    void aRoleThatCouldNotSilenceMailGainsNothing() throws IOException {

        seedOrganization("comm-backfill-member-org", "ENTERPRISE");
        var member = seedRole("comm-backfill-member-org", "Member", "member:read");

        runMigration();

        assertThat(permissionsOf(member)).containsExactly("member:read");
    }

    @Test
    void runningTheMigrationTwiceDoesNotDuplicateOrFail() throws IOException {

        seedOrganization("comm-backfill-idempotent", "ENTERPRISE");
        var owner = seedRole("comm-backfill-idempotent", "Owner", ORGANIZATION_WRITE);

        runMigration();
        runMigration();

        assertThat(permissionsOf(owner)).containsExactlyInAnyOrder(ORGANIZATION_WRITE, COMMUNICATION_WRITE);
    }

    private Long seedRole(String organizationId, String name, String... permissions) {

        var granted = Arrays.stream(permissions).map(code -> RolePermissionEntity.builder().permission(code).build())
                .collect(Collectors.toSet());
        return roles.save(RoleEntity.builder().organizationId(organizationId).name(name).system(true)
                .slug(name.toLowerCase(Locale.ROOT)).permissions(granted).build()).getId();
    }

    private Set<String> permissionsOf(Long roleId) {

        return roles.findById(roleId).orElseThrow().getPermissions().stream().map(RolePermissionEntity::getPermission)
                .collect(Collectors.toSet());
    }

    /**
     * The stamps are bound, not {@code now()}: this repo drives every timestamp from the application side, and a test
     * fixture that reaches for the database clock is the same pattern the codebase is in the middle of sweeping out.
     */
    private void seedOrganization(String id, String kind) {

        jdbc.update(
                "INSERT INTO organization (id, name, kind, created_at, updated_at)"
                        + " VALUES (:id, :name, :kind, :at, :at)",
                Map.of("id", id, "name", id, "kind", kind, "at", OffsetDateTime.ofInstant(SEEDED_AT, ZoneOffset.UTC)));
    }

    private void runMigration() throws IOException {

        jdbc.getJdbcTemplate().execute(new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8));
    }
}
