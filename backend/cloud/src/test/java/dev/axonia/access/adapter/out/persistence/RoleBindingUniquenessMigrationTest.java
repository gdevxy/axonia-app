package dev.axonia.access.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies V20 on both halves of what it does: the constraint that stops a role from being granted twice, and the
 * dedupe that has to clear the way for it on a live database.
 *
 * <p>
 * Flyway has already added the constraint at container start, so the pre-fix state this migration was written for can
 * no longer be created - which is exactly why the dedupe test drops the constraint first, seeds the duplicate rows the
 * old schema allowed, and then replays the real script off the classpath. @DataJdbcTest rolls the transaction back, and
 * Postgres DDL is transactional, so the dropped constraint is restored with it.
 */
class RoleBindingUniquenessMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V20__one_role_binding_per_subject_and_role.sql";
    private static final String CONSTRAINT = "role_binding_subject_role_unique";
    private static final String ORG = "binding-uniqueness";

    @Autowired
    private RoleBindingRepository bindings;

    @Autowired
    private RoleRepository roles;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void grantingTheSameRoleToTheSameSubjectTwiceIsRejectedBySchema() {

        seedOrganization();
        var roleId = seedRole("Admin");
        bindings.save(binding(roleId, "USER", "u1"));

        assertThatThrownBy(() -> bindings.save(binding(roleId, "USER", "u1")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theSameRoleReachedByAGroupIsNotTheSameBinding() {

        seedOrganization();
        var roleId = seedRole("Admin");
        bindings.save(binding(roleId, "USER", "u1"));

        // A person holding Admin directly and a group also bound to Admin are distinct grants with distinct
        // provenance - the constraint keys on the subject, so it must not collapse them.
        assertThat(bindings.save(binding(roleId, "GROUP", "admins")).getId()).isNotNull();
    }

    @Test
    void twoRolesForOneSubjectStayIndependent() {

        seedOrganization();
        bindings.save(binding(seedRole("Admin"), "USER", "u1"));

        assertThat(bindings.save(binding(seedRole("Auditor"), "USER", "u1")).getId()).isNotNull();
    }

    @Test
    void existsByLooksTheGrantUpOnTheRealSchema() {

        seedOrganization();
        var roleId = seedRole("Admin");
        bindings.save(binding(roleId, "USER", "u1"));

        assertThat(bindings.existsByOrganizationIdAndSubjectTypeAndSubjectIdAndRoleId(ORG, "USER", "u1", roleId))
                .isTrue();
        assertThat(
                bindings.existsByOrganizationIdAndSubjectTypeAndSubjectIdAndRoleId(ORG, "USER", "someone-else", roleId))
                .isFalse();
    }

    @Test
    void theDedupeKeepsTheOriginalGrantAndClearsTheTwins() throws IOException {

        seedOrganization();
        var roleId = seedRole("Admin");
        var otherRoleId = seedRole("Auditor");
        dropConstraint();
        var original = insertBindingBypassingTheRepository(roleId, "USER", "u1");
        var twin = insertBindingBypassingTheRepository(roleId, "USER", "u1");
        var untouched = insertBindingBypassingTheRepository(otherRoleId, "USER", "u1");

        runMigration();

        assertThat(idsFor(ORG)).containsExactlyInAnyOrder(original, untouched).doesNotContain(twin);
    }

    @Test
    void theDedupeLeavesTheConstraintInPlaceAfterwards() throws IOException {

        seedOrganization();
        var roleId = seedRole("Admin");
        dropConstraint();
        insertBindingBypassingTheRepository(roleId, "USER", "u1");
        insertBindingBypassingTheRepository(roleId, "USER", "u1");

        runMigration();

        assertThatThrownBy(() -> bindings.save(binding(roleId, "USER", "u1")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private RoleBindingEntity binding(Long roleId, String subjectType, String subjectId) {

        return RoleBindingEntity.builder().organizationId(ORG).subjectType(subjectType).subjectId(subjectId)
                .roleId(roleId).build();
    }

    private void seedOrganization() {

        jdbc.update(
                "INSERT INTO organization (id, name, kind, created_at, updated_at)"
                        + " VALUES (:id, :id, 'ENTERPRISE', :now, :now)",
                Map.of("id", ORG, "now", java.sql.Timestamp.from(Instant.parse("2026-07-30T00:00:00Z"))));
    }

    private Long seedRole(String name) {

        return roles.save(RoleEntity.builder().organizationId(ORG).name(name).description(name).system(false)
                .slug(name.toLowerCase(Locale.ROOT)).permissions(Set.of()).build()).getId();
    }

    /** The duplicate rows the pre-V20 schema allowed; the repository's own save can no longer produce them. */
    private Long insertBindingBypassingTheRepository(Long roleId, String subjectType, String subjectId) {

        return jdbc.queryForObject(
                "INSERT INTO role_binding (organization_id, subject_type, subject_id, role_id, version,"
                        + " created_at, updated_at) VALUES (:org, :type, :subject, :role, 0, :now, :now) RETURNING id",
                Map.of("org", ORG, "type", subjectType, "subject", subjectId, "role", roleId, "now",
                        java.sql.Timestamp.from(Instant.parse("2026-07-30T00:00:00Z"))),
                Long.class);
    }

    private List<Long> idsFor(String organizationId) {

        return jdbc.queryForList("SELECT id FROM role_binding WHERE organization_id = :org",
                Map.of("org", organizationId), Long.class);
    }

    private void dropConstraint() {

        jdbc.getJdbcTemplate().execute("ALTER TABLE public.role_binding DROP CONSTRAINT " + CONSTRAINT);
    }

    private void runMigration() throws IOException {

        jdbc.getJdbcTemplate().execute(new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8));
    }
}
