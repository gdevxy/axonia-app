package dev.axonia.access.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/** Flyway already ran the migration at container start, so each test seeds the old shape and replays the script. */
class BillingPermissionRemovalMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud/V156__remove_billing_permissions.sql";

    private static final String ORG = "billing-permission-org";

    @Autowired
    private RoleRepository roles;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aSystemRoleLosesBothAndKeepsTheRest() throws IOException {

        // given
        var owner = role("Owner").system(true).slug("owner")
                .permissions(permissions("billing:read", "billing:pay", "member:read")).build();
        var saved = roles.save(owner);

        // when
        runMigration();

        // then
        assertThat(permissionsOf(saved)).containsExactly("member:read");
    }

    @Test
    void aCompanysOwnRoleStillLoadsAndCanBeEditedAfterLosingThem() throws IOException {

        // given
        var saved = roles
                .save(role("Finance").system(false).permissions(permissions("billing:read", "role:read")).build());
        runMigration();

        // when
        var loaded = roles.findById(saved.getId()).orElseThrow();
        roles.save(loaded.toBuilder().name("Bookkeeping").build());

        // then
        assertThat(roles.findById(saved.getId()).orElseThrow().getName()).isEqualTo("Bookkeeping");
        assertThat(permissionsOf(saved)).containsExactly("role:read");
    }

    private RoleEntity.RoleEntityBuilder role(String name) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) "
                + "VALUES (?, 'Company', 'ENTERPRISE', now(), now()) ON CONFLICT (id) DO NOTHING", ORG);
        return RoleEntity.builder().organizationId(ORG).name(name);
    }

    private static Set<RolePermissionEntity> permissions(String... codes) {

        return Arrays.stream(codes).map(code -> RolePermissionEntity.builder().permission(code).build())
                .collect(Collectors.toSet());
    }

    private Set<String> permissionsOf(RoleEntity role) {

        return roles.findById(role.getId()).orElseThrow().getPermissions().stream()
                .map(RolePermissionEntity::getPermission).collect(Collectors.toSet());
    }

    private void runMigration() throws IOException {

        jdbc.execute(new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8));
    }
}
