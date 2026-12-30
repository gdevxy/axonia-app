package dev.axonia.hub.domain;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;

import dev.axonia.hub.application.HubProvisioner;
import dev.axonia.hub.application.HubService;
import dev.axonia.hub.application.ProvisionHubRequest;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The hub-deletion safety net: provisions two hubs, seeds content in every content module, purges one, then sweeps
 * information_schema for ANY table carrying an organization_id column and asserts the purged org left zero rows
 * anywhere — so a future module that adds an org-scoped table without an OrganizationDataPurger fails this test, not
 * production. Children without an organization_id column are covered by FK integrity: leftover children would have
 * aborted the purge transaction itself.
 *
 * <p>
 * The sweep alone would pass for an over-broad purger that wipes a table for every org, not just the one being deleted
 * — a missing {@code WHERE organization_id} leftover-check can't catch that, since it only ever looks at the DOOMED
 * org. So this test also asserts, post-purge, that the SURVIVOR still has its rows in every table it should — and to
 * make that assertion non-vacuous, {@link #POPULATED_TABLES} names every org-scoped table a freshly provisioned +
 * content-seeded hub actually populates, and pre-purge non-zero counts are asserted for all of them. This is
 * deliberately narrower than the full {@link #organizationScopedTables()} sweep: several swept tables are legitimately
 * empty for a hub with no SCIM/SSO/directory sync or social activity yet ({@code scim_token}, {@code sso_connection},
 * {@code directory_group}, {@code directory_group_member}, {@code contribution_love}, {@code topic_vote},
 * {@code session_attendance}, expertise side-tables, …) — those stay covered only by the zero-leftover sweep and by
 * their own module's purger unit tests.
 */
@SpringBootTest
@ActiveProfiles("DEV")
class HubDeletionIntegrationTest {

    private static final String DOOMED = "doomed-hub";
    private static final String SURVIVOR = "survivor-hub";

    /**
     * Every org-scoped table a freshly provisioned hub is expected to hold at least one row in: the registry row and
     * initial community from {@code HubProvisioner#provisionHub} itself (org, community, community_kind vocabulary,
     * membership, role + role_binding from {@code AccessSeeder}, artifact_type + event_section_type vocabulary
     * defaults), plus one row per content module seeded by {@link #seedContentGraph}.
     */
    private static final List<String> POPULATED_TABLES = List.of("organization", "communities", "community_kind",
            "memberships", "role", "role_binding", "artifact_type", "event_section_type", "event_series",
            "community_session", "topic", "artifact", "recognized_contribution", "bookmark", "expertise_signal",
            "identity_user", "community_invite");

    @Autowired
    private HubProvisioner provisioner;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private Organizations organizations;

    @Autowired
    private OrganizationRegistry organizationService;

    @Test
    void purgeLeavesZeroRowsInEveryOrganizationScopedTable() {
        // given — two fully furnished hubs, each with content in every content module
        provisionWithContent(DOOMED);
        provisionWithContent(SURVIVOR);

        // sanity — the seeds are actually visible before purge, or the zero-assertions below would be vacuous
        var tables = organizationScopedTables();
        POPULATED_TABLES.forEach(table -> assertThat(countFor(table, DOOMED)).as("pre-purge count of %s", table)
                .isGreaterThanOrEqualTo(1));

        // when
        OrganizationScope.runAs(DOOMED, () -> {
            provisioner.purgeHub(DOOMED);
            return null;
        });

        // then — no table anywhere still holds a row for the purged org…
        var leftovers = tables.stream().filter(table -> countFor(table, DOOMED) > 0).toList();
        assertThat(leftovers).isEmpty();
        // …and the survivor still has its rows in every table it should — reusing the pre-purge `tables`/
        // POPULATED_TABLES list is safe here since purgeHub does no DDL, so the table set can't have changed
        POPULATED_TABLES.forEach(table -> assertThat(countFor(table, SURVIVOR)).as("post-purge count of %s", table)
                .isGreaterThanOrEqualTo(1));

        // and — the ghost-tenant regression: no stale-token request can resurrect the doomed org. A caller whose
        // JWT still carries org=DOOMED (exactly the repeat-DELETE / stale-token scenario) hits current() — a pure
        // read now — and 404s instead of re-minting the registry row. OrganizationScope.runAs is not usable here:
        // it authenticates as the internal hub-provisioning principal, not a JwtAuthenticationToken, and
        // current()/CurrentToken require the latter — so a real stale-token caller is simulated directly instead.
        actAsStaleTokenFor(DOOMED);
        assertThatThrownBy(organizations::current).isInstanceOf(NotFoundException.class);
        // …that failed current() call didn't recreate anything — the same provisioner-level existence check
        // HubService.create runs pre-flight still finds the slug genuinely free, so it is creatable again.
        assertThat(OrganizationScope.runAs(DOOMED, () -> organizationService.organizationExists(DOOMED))).isFalse();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /** Simulates a still-valid access token scoped to an organization that no longer exists locally. */
    private static void actAsStaleTokenFor(String organizationId) {
        var jwt = Jwt.withTokenValue("stale-token").header("alg", "none").subject("stale-subject")
                .claim("org", organizationId).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    /**
     * Provisions a fresh hub (registry row, access, vocabulary defaults, initial community — the real
     * {@link HubProvisioner#provisionHub} path, exactly as {@link HubService#create} builds the request) then, still
     * under the hub's RLS scope, seeds one representative row per content module so the sweep has something real to
     * find and purge.
     */
    private void provisionWithContent(String slug) {
        OrganizationScope.runAs(slug, () -> {
            provisioner.provisionHub(ProvisionHubRequest.builder().organizationId(slug).name("Sweep " + slug)
                    .visibility(HubVisibility.PRIVATE).tagline("Safety-net sweep fixture").publicAddress(null)
                    .creatorSubject("user-" + slug).creatorLabel("Sweep Owner").build());
            seedContentGraph(slug);
            return null;
        });
    }

    /**
     * One row in each of: event_series, community_session, topic, artifact, recognized_contribution, bookmark,
     * expertise_signal, identity_user — reusing the INSERT shapes verified by the module purger tests (Tasks 2–5),
     * wired to the hub's own provisioned community.
     */
    private void seedContentGraph(String org) {
        var communityId = jdbc.queryForObject("SELECT id FROM communities WHERE organization_id = :org",
                Map.of("org", org), Long.class);

        var typeId = jdbc.queryForObject(
                "INSERT INTO artifact_type (organization_id, label, created_at, updated_at, "
                        + "version) VALUES (:org, 'Sweep Test Type', now(), now(), 0) RETURNING id",
                Map.of("org", org), Long.class);

        var artifactId = jdbc.queryForObject(
                "INSERT INTO artifact (organization_id, community_id, type_id, title, description, url, "
                        + "contributor_user_id, status, search_document, created_at, updated_at, version) "
                        + "VALUES (:org, :communityId, :typeId, 'Sweep Test Artifact', '', "
                        + "'https://example.test/sweep', 'sweep-user', 'PUBLISHED', 'sweep test artifact', now(), "
                        + "now(), 0) RETURNING id",
                Map.of("org", org, "communityId", communityId, "typeId", typeId), Long.class);

        var seriesId = jdbc.queryForObject(
                "INSERT INTO event_series (organization_id, community_id, title, cadence_count, cadence_unit, status, "
                        + "created_at, updated_at, version, starts_on, time_zone) VALUES (:org, :communityId, "
                        + "'Sweep Test Series', 1, 'WEEK', 'ACTIVE', now(), now(), 0, CURRENT_DATE, 'UTC') RETURNING id",
                Map.of("org", org, "communityId", communityId), Long.class);

        jdbc.update("INSERT INTO community_session (organization_id, series_id, community_id, status, scheduled_at, "
                + "notes, recording_url, has_time, created_at, updated_at, version, occurrence_date) VALUES (:org, "
                + ":seriesId, :communityId, 'SCHEDULED', now(), '', '', true, now(), now(), 0, CURRENT_DATE)",
                Map.of("org", org, "seriesId", seriesId, "communityId", communityId));

        jdbc.update(
                "INSERT INTO topic (organization_id, community_id, title, description, proposer_user_id, "
                        + "status, created_at, updated_at, version) VALUES (:org, :communityId, 'Sweep Test "
                        + "Topic', '', 'sweep-user', 'PROPOSED', now(), now(), 0)",
                Map.of("org", org, "communityId", communityId));

        jdbc.update(
                "INSERT INTO recognized_contribution (organization_id, contribution_type, contribution_id, "
                        + "community_id, title, occurred_at, created_at, updated_at, version) "
                        + "VALUES (:org, 'ARTIFACT', :artifactId, :communityId, 'Sweep Test Contribution', "
                        + "now(), now(), now(), 0)",
                Map.of("org", org, "artifactId", artifactId, "communityId", communityId));

        jdbc.update(
                "INSERT INTO bookmark (organization_id, community_id, saveable_type, saveable_id, "
                        + "member_user_id, source_author_user_id, created_at, updated_at, version) VALUES (:org, "
                        + ":communityId, 'ARTIFACT', :artifactId, 'sweep-user', 'sweep-author', now(), now(), 0)",
                Map.of("org", org, "communityId", communityId, "artifactId", artifactId));

        jdbc.update(
                "INSERT INTO expertise_signal (organization_id, community_id, user_id, tag, signal_type, "
                        + "source_type, source_id, occurred_at) VALUES (:org, :communityId, 'sweep-user', 'java', "
                        + "'CONTRIBUTED', 'ARTIFACT', :artifactId, now())",
                Map.of("org", org, "communityId", communityId, "artifactId", artifactId));

        jdbc.update("INSERT INTO identity_user (organization_id, user_id, display_name, email, scim_id, arrival, "
                + "created_at, updated_at, version) VALUES (:org, 'sweep-user', 'Sweep Test User', "
                + "'sweep@example.test', 'scim-sweep-user', 'SYNCED', now(), now(), 0)", Map.of("org", org));

        jdbc.update(
                "INSERT INTO community_invite (organization_id, code, created_by, use_count, created_at, "
                        + "updated_at, version) VALUES (:org, :code, 'sweep-user', 0, now(), now(), 0)",
                Map.of("org", org, "code", "sweep-" + org));
    }

    private List<String> organizationScopedTables() {
        return jdbc.queryForList("""
                SELECT table_name FROM information_schema.columns
                WHERE column_name = 'organization_id' AND table_schema = 'public'
                UNION SELECT 'organization'""", Map.of(), String.class);
    }

    private long countFor(String table, String org) {
        var idColumn = "organization".equals(table) ? "id" : "organization_id";
        return OrganizationScope.runAs(org,
                () -> jdbc.queryForObject("SELECT count(*) FROM %s WHERE %s = :org".formatted(table, idColumn),
                        Map.of("org", org), Long.class));
    }
}
