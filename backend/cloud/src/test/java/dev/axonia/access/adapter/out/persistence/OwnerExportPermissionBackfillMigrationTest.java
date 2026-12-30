package dev.axonia.access.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
 * Verifies V19 against exactly the gap task-22's real-stack run found: {@code AccessSeeder} write-once-seeds a system
 * Owner role with the {@code Permission} catalog as it stood at that Organization's creation, and never revisits an
 * already-seeded role when the catalog grows. {@code Permission.ORGANIZATION_EXPORT} shipped after axonia.dev's own
 * {@code default} enterprise Organization had already been seeded, so its real Owner - a member of the
 * {@code axonia-org-admins} group, holding every other enterprise-only permission including {@code sso:write} - saw
 * "You don't have access to this" on {@code /admin/data-export} with no indication why.
 *
 * <p>
 * Flyway has already run V19 at container start, against a role table that did not yet hold this fixture's rows, so
 * each test seeds its own pre-fix-shaped role and then replays the real migration script off the classpath. The
 * migration's own {@code NOT EXISTS} guard is what a second run on a since-repaired row would hit, so re-running it
 * here is the idempotency proof, not just a formality.
 */
class OwnerExportPermissionBackfillMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V19__backfill_owner_export_permission.sql";
    private static final String EXPORT = "organization:export";

    @Autowired
    private RoleRepository roles;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void anEnterpriseOwnerRoleSeededBeforeTheExportPermissionExistedGainsIt() throws IOException {

        seedOrganization("backfill-enterprise", "ENTERPRISE");
        var owner = roles.save(RoleEntity.builder().organizationId("backfill-enterprise").name("Owner").system(true)
                .slug("owner").permissions(permissionSet("sso:read")).build());

        runMigration();

        assertThat(permissionsOf(owner.getId())).containsExactlyInAnyOrder("sso:read", EXPORT);
    }

    @Test
    void aHubOwnerRoleNeverGainsIt() throws IOException {

        seedOrganization("backfill-hub", "HUB");
        var owner = roles.save(RoleEntity.builder().organizationId("backfill-hub").name("Owner").system(true)
                .slug("owner").permissions(permissionSet("community:create")).build());

        runMigration();

        assertThat(permissionsOf(owner.getId())).containsExactly("community:create");
    }

    @Test
    void anEnterpriseMemberRoleNeverGainsIt() throws IOException {

        seedOrganization("backfill-member-org", "ENTERPRISE");
        var member = roles.save(RoleEntity.builder().organizationId("backfill-member-org").name("Member").system(true)
                .slug("member").permissions(Set.of()).build());

        runMigration();

        assertThat(permissionsOf(member.getId())).isEmpty();
    }

    @Test
    void runningTheMigrationTwiceDoesNotDuplicateOrFail() throws IOException {

        seedOrganization("backfill-idempotent", "ENTERPRISE");
        var owner = roles.save(RoleEntity.builder().organizationId("backfill-idempotent").name("Owner").system(true)
                .slug("owner").permissions(Set.of()).build());

        runMigration();
        runMigration();

        assertThat(permissionsOf(owner.getId())).containsExactly(EXPORT);
    }

    private Set<RolePermissionEntity> permissionSet(String code) {

        return Set.of(RolePermissionEntity.builder().permission(code).build());
    }

    private Set<String> permissionsOf(Long roleId) {

        return roles.findById(roleId).orElseThrow().getPermissions().stream().map(RolePermissionEntity::getPermission)
                .collect(Collectors.toSet());
    }

    private void seedOrganization(String id, String kind) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                + " VALUES (:id, :name, :kind, now(), now())", Map.of("id", id, "name", id, "kind", kind));
    }

    private void runMigration() throws IOException {

        jdbc.getJdbcTemplate().execute(new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8));
    }
}
