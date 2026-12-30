package dev.axonia.access.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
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
 * Flyway already ran the migration at container start, so each test seeds the pre-fix shape and replays the script.
 */
class HubCommunityCreatePermissionRemovalMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud/V131__remove_community_create_from_hub_roles.sql";
    private static final String COMMUNITY_CREATE = "community:create";

    @Autowired
    private RoleRepository roles;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void aHubOwnerRoleLosesCommunityCreateAndKeepsTheRest() throws IOException {

        // given
        seedOrganization("strip-hub-owner", "HUB");
        var owner = roles.save(RoleEntity.builder().organizationId("strip-hub-owner").name("Owner").system(true)
                .slug("owner").permissions(permissionSet(COMMUNITY_CREATE, "member:read")).build());

        // when
        runMigration();

        // then
        assertThat(permissionsOf(owner.getId())).containsExactly("member:read");
    }

    @Test
    void aHubCustomRoleDuplicatedFromTheOwnerLosesIt() throws IOException {

        // given
        seedOrganization("strip-hub-custom", "HUB");
        var custom = roles.save(RoleEntity.builder().organizationId("strip-hub-custom").name("Owner copy").system(false)
                .permissions(permissionSet(COMMUNITY_CREATE, "role:read")).build());

        // when
        runMigration();

        // then
        assertThat(permissionsOf(custom.getId())).containsExactly("role:read");
    }

    @Test
    void anEnterpriseRoleKeepsIt() throws IOException {

        // given
        seedOrganization("strip-enterprise", "ENTERPRISE");
        var owner = roles.save(RoleEntity.builder().organizationId("strip-enterprise").name("Owner").system(true)
                .slug("owner").permissions(permissionSet(COMMUNITY_CREATE, "member:read")).build());

        // when
        runMigration();

        // then
        assertThat(permissionsOf(owner.getId())).containsExactlyInAnyOrder(COMMUNITY_CREATE, "member:read");
    }

    @Test
    void runningTheMigrationTwiceIsHarmless() throws IOException {

        // given
        seedOrganization("strip-hub-twice", "HUB");
        var owner = roles.save(RoleEntity.builder().organizationId("strip-hub-twice").name("Owner").system(true)
                .slug("owner").permissions(permissionSet(COMMUNITY_CREATE)).build());

        // when
        runMigration();
        runMigration();

        // then
        assertThat(permissionsOf(owner.getId())).isEmpty();
    }

    private Set<RolePermissionEntity> permissionSet(String... codes) {

        return Arrays.stream(codes).map(code -> RolePermissionEntity.builder().permission(code).build())
                .collect(Collectors.toSet());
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
