package dev.axonia.broker.adapter.out.persistence;

import java.sql.DriverManager;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import dev.axonia.DedicatedPostgresContainer;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The half of {@link DuplicateAliasGuard} the ordinary suite cannot prove.
 *
 * <p>
 * Two things would pass for the wrong reason anywhere else. jdbc:tc connects as the table owner, and ownership bypasses
 * Row-Level Security and column privileges outright, so a guard missing a grant or a SELECT policy - V79's on
 * {@code sso_connection}, V86's on {@code sso_connection_domain} - stays green everywhere and then refuses nothing at
 * all in production: it would see zero rows and report every alias as solely held, which is exactly the answer that
 * lets two Organizations share one alias. And a guard accidentally re-pointed at the primary, RLS-scoped pool would
 * answer the same way, because the other Organization's row is invisible there by construction.
 *
 * <p>
 * Both tables are exercised, because a connection holds aliases in both and only one of them is reachable through
 * {@code sso_connection}. A derived route alias appears nowhere but {@code sso_connection_domain}, so a guard reading
 * only the older table would wave every fanned-out route straight through.
 *
 * <p>
 * So this class takes a dedicated, throwaway Testcontainers Postgres rather than the shared jdbc:tc container, with the
 * app datasource overridden to {@code axonia_app} and the tenant-discovery pool overridden to
 * {@code axonia_communication_read} against that same container. Both overrides matter here, and
 * {@link #theScopedPoolCannotSeeTheOtherHoldersRowTheGuardAnswersFrom()} plays them against each other: the same alias,
 * read twice, answering differently depending on which pool asked.
 */
@SpringBootTest
@ActiveProfiles("DEV")
@Testcontainers
class DuplicateAliasGuardRlsTest {

    @Container
    static final DedicatedPostgresContainer PG = new DedicatedPostgresContainer();

    /** The alias both seeded Organizations hold, in the bare pre-namespacing shape a legacy row still carries. */
    private static final String SHARED_ALIAS = "okta";

    /** The alias only one of them holds - every legacy row that was never duplicated looks like this. */
    private static final String SOLE_ALIAS = "ping";

    /**
     * A per-domain route alias two Organizations both carry. It appears in no {@code sso_connection} row at all, so it
     * is refused only if the guard reads {@code sso_connection_domain} as well.
     */
    private static final String SHARED_ROUTE_ALIAS = "okta--a-example";

    /** The route-alias counterpart of {@link #SOLE_ALIAS}: one Organization, one route, nothing to refuse. */
    private static final String SOLE_ROUTE_ALIAS = "ping--c-example";

    /**
     * The alias one Organization holds as a base alias while a second routes a domain through it. Legacy bare aliases
     * are not namespaced, so nothing in the schema keeps the two apart, and neither table on its own can see the
     * duplicate: {@code sso_connection} knows one holder, {@code sso_connection_domain} knows the other.
     */
    private static final String CROSS_TABLE_ALIAS = "radius";

    @DynamicPropertySource
    static void dataSourceProps(DynamicPropertyRegistry registry) {
        // Flyway migrates as the superuser - creates schema, axonia_app role, and RLS policies.
        registry.add("spring.flyway.url", PG::getJdbcUrl);
        registry.add("spring.flyway.user", PG::getUsername);
        registry.add("spring.flyway.password", PG::getPassword);

        // App datasource connects as the least-privilege role, subject to RLS.
        registry.add("spring.datasource.url", PG::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "axonia_app");
        registry.add("spring.datasource.password", () -> "axonia_app");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");

        // The tenant-discovery pool - the one DuplicateAliasGuard actually runs on - connects as
        // axonia_communication_read against this same dedicated container, instead of the shared jdbc:tc
        // container's superuser connection the rest of the suite's TenantDiscoveryPool wiring uses. Without this
        // override every assertion below would pass through ownership, bypassing both the RLS policy and the
        // column grant V79 adds, which is the trap this class exists to catch.
        registry.add("axonia.tenant-discovery.datasource.url", PG::getJdbcUrl);
        registry.add("axonia.tenant-discovery.datasource.username", () -> "axonia_communication_read");
        registry.add("axonia.tenant-discovery.datasource.password", () -> "communication_read");
        registry.add("axonia.tenant-discovery.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    /**
     * Seed flag: seeding uses DriverManager (bypasses RLS) and must happen after the Spring context is fully loaded
     * (and therefore after Flyway has created the schema). @BeforeEach is the earliest hook that reliably runs
     * post-context-load; the flag prevents repeated inserts across test methods. It is set only once the insert has
     * succeeded, so a seeding failure keeps surfacing rather than leaving the rest of the class asserting against an
     * empty table.
     */
    private static final AtomicBoolean SEEDED = new AtomicBoolean(false);

    @Autowired
    private DuplicateAliasGuard guard;

    @Autowired
    @Qualifier("tenantDiscoveryJdbcClient")
    private JdbcClient discoveryJdbc;

    @Autowired
    private NamedParameterJdbcTemplate scopedJdbc;

    @BeforeEach
    void seedOnce() throws Exception {
        if (!SEEDED.get()) {
            // Superuser connection bypasses RLS so both Organizations' rows are inserted unconditionally. This is
            // precisely the state that could arise before new aliases were namespaced: one realm-global Keycloak
            // identity provider, two sso_connection rows claiming it, one per Organization.
            asSuperuser(
                    """
                            INSERT INTO sso_connection (organization_id, protocol, display_name, status, email_domains, keycloak_idp_alias, health, provider, created_at, updated_at, version)
                            VALUES ('alias-holder-a', 'OIDC', 'Legacy Okta', 'ENABLED', '', 'okta', 'HEALTHY', 'GENERIC_OIDC', now(), now(), 0),
                                   ('alias-holder-b', 'OIDC', 'Legacy Okta', 'ENABLED', '', 'okta', 'HEALTHY', 'GENERIC_OIDC', now(), now(), 0),
                                   ('alias-holder-a', 'OIDC', 'Legacy Ping', 'ENABLED', '', 'ping', 'HEALTHY', 'GENERIC_OIDC', now(), now(), 0),
                                   ('alias-holder-a', 'OIDC', 'Legacy Radius', 'ENABLED', '', 'radius', 'HEALTHY', 'GENERIC_OIDC', now(), now(), 0)
                            """);
            // The same shape one level down: two Organizations routing different domains through one derived alias.
            // uq_sso_connection_domain is unique on domain, not on alias, so nothing in the schema prevents it - and
            // this alias exists in no sso_connection row, which is what makes it unreachable from the older query.
            asSuperuser(
                    """
                            INSERT INTO sso_connection_domain (sso_connection_id, organization_id, domain, keycloak_idp_alias, created_at, updated_at, version)
                            SELECT c.id, c.organization_id, d.domain, d.alias, now(), now(), 0
                            FROM (VALUES ('alias-holder-a', 'okta', 'a.example', 'okta--a-example'),
                                         ('alias-holder-b', 'okta', 'b.example', 'okta--a-example'),
                                         ('alias-holder-a', 'ping', 'c.example', 'ping--c-example'),
                                         ('alias-holder-b', 'okta', 'e.example', 'radius'))
                                 AS d(org, base, domain, alias)
                            JOIN sso_connection c ON c.organization_id = d.org AND c.keycloak_idp_alias = d.base
                            """);
            SEEDED.set(true);
        }
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /**
     * Not decoration, and the reason every assertion below means anything: the Testcontainers superuser owns
     * {@code sso_connection} and ownership bypasses both Row-Level Security and column privileges outright, so a class
     * wired to it would pass every assertion here while certifying nothing about production.
     */
    @Test
    void theConnectionIsTheLeastPrivilegedRoleNotTheSchemaOwner() {

        assertThat(discoveryJdbc.sql("SELECT current_user").query(String.class).single())
                .isEqualTo("axonia_communication_read");
    }

    @Test
    void anAliasASecondOrganizationAlsoHoldsIsRefused() {

        assertThatThrownBy(() -> OrganizationScope.runAs("alias-holder-a", () -> guard.requireSoleHolder(SHARED_ALIAS)))
                .isInstanceOf(ConflictException.class).hasFieldOrPropertyWithValue("code", "SSO_ALIAS_SHARED")
                .hasMessageContaining(SHARED_ALIAS);
    }

    /** The refusal is symmetric: neither holder is the rightful one, because nothing in the data says which is. */
    @Test
    void theOtherHolderOfTheSameAliasIsRefusedToo() {

        assertThatThrownBy(() -> OrganizationScope.runAs("alias-holder-b", () -> guard.requireSoleHolder(SHARED_ALIAS)))
                .isInstanceOf(ConflictException.class).hasFieldOrPropertyWithValue("code", "SSO_ALIAS_SHARED");
    }

    /**
     * The case that must keep working. Every legacy bare alias that was never duplicated is this one, and a guard that
     * fired on it would lock a working tenant out of editing and deleting its own connection - worse than the finding
     * it closes.
     */
    @Test
    void anAliasOnlyOneOrganizationHoldsIsAllowed() {

        assertThatCode(() -> OrganizationScope.runAs("alias-holder-a", () -> guard.requireSoleHolder(SOLE_ALIAS)))
                .doesNotThrowAnyException();
    }

    /**
     * The half no {@code sso_connection} query can answer. A derived route alias lives only in
     * {@code sso_connection_domain}, so a guard that never learned to read that table reports every fanned-out route as
     * solely held - and the second Organization's update then PUTs straight over the first one's identity provider.
     */
    @Test
    void aRouteAliasASecondOrganizationAlsoRoutesIsRefused() {

        assertThatThrownBy(
                () -> OrganizationScope.runAs("alias-holder-a", () -> guard.requireSoleHolder(SHARED_ROUTE_ALIAS)))
                .isInstanceOf(ConflictException.class).hasFieldOrPropertyWithValue("code", "SSO_ALIAS_SHARED")
                .hasMessageContaining(SHARED_ROUTE_ALIAS);
    }

    /**
     * The case that has to keep working once routing fans out: every ordinary connection's derived aliases are held by
     * nobody else, and a guard firing on them would refuse every second-domain update there is.
     */
    @Test
    void aRouteAliasOnlyOneOrganizationRoutesIsAllowed() {

        assertThatCode(() -> OrganizationScope.runAs("alias-holder-a", () -> guard.requireSoleHolder(SOLE_ROUTE_ALIAS)))
                .doesNotThrowAnyException();
    }

    /**
     * The duplicate neither table can see on its own: {@code alias-holder-a} holds {@value #CROSS_TABLE_ALIAS} as the
     * base alias of one of its connections, and {@code alias-holder-b} routes a domain of its own through the same
     * realm-global name. A query over {@code sso_connection} alone counts one holder and allows the write; a query over
     * {@code sso_connection_domain} alone counts one holder and allows it too. Only the union refuses.
     */
    @Test
    void anAliasOneOrganizationHoldsAndAnotherRoutesIsRefused() {

        assertThatThrownBy(
                () -> OrganizationScope.runAs("alias-holder-a", () -> guard.requireSoleHolder(CROSS_TABLE_ALIAS)))
                .isInstanceOf(ConflictException.class).hasFieldOrPropertyWithValue("code", "SSO_ALIAS_SHARED")
                .hasMessageContaining(CROSS_TABLE_ALIAS);
    }

    /**
     * The {@code sso_connection_domain} counterpart of
     * {@link #aGuardThatCanSeeNothingRefusesInsteadOfReportingASoleHolder()}. V86 grants this role its own columns and
     * its own SELECT policy, so the guard has two ways to go blind and each has to fail closed on its own.
     *
     * <p>
     * The positive control at the top is what makes this discriminating rather than decorative. Asserting only the
     * blinded half would pass against a guard that never read {@code sso_connection_domain} at all: that guard also
     * answers zero for a route alias, because no {@code sso_connection} row carries one. Pinning both verdicts on the
     * same alias - refused as SHARED while the policy stands, refused as UNVERIFIABLE once it is dropped - can only
     * hold for a guard that actually reads the table.
     */
    @Test
    void aGuardBlindToTheRouteTableRefusesInsteadOfReportingASoleHolder() throws Exception {

        // given: with the V86 policy in place the alias is refused because a second Organization routes it
        assertThatThrownBy(
                () -> OrganizationScope.runAs("alias-holder-a", () -> guard.requireSoleHolder(SHARED_ROUTE_ALIAS)))
                .isInstanceOf(ConflictException.class).hasFieldOrPropertyWithValue("code", "SSO_ALIAS_SHARED");

        // when: the policy is gone, so axonia_communication_read sees no route rows and no error either
        asSuperuser("DROP POLICY communication_read ON public.sso_connection_domain");
        try {
            // then: the verdict changes to blind rather than to sole holder
            assertThatThrownBy(
                    () -> OrganizationScope.runAs("alias-holder-a", () -> guard.requireSoleHolder(SHARED_ROUTE_ALIAS)))
                    .isInstanceOf(ConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "SSO_ALIAS_UNVERIFIABLE");
        } finally {
            asSuperuser("CREATE POLICY communication_read ON public.sso_connection_domain "
                    + "FOR SELECT TO axonia_communication_read USING (true)");
        }
    }

    /**
     * The two pools, asked the same question, answering differently - which is the whole point of routing this check
     * through the tenant-discovery pool.
     *
     * <p>
     * Scoped to {@code alias-holder-a}, the primary pool sees exactly one row carrying the shared alias: its own. That
     * is RLS working, and it is also why a guard issued through that pool would conclude "sole holder" and wave the
     * ambiguous write straight through. The tenant-discovery pool carries no {@code app.current_org} GUC at all -
     * asserted here off the pool itself rather than off {@link SecurityContextHolder}, which that pool never consults -
     * and from inside that same active scope it still sees the other Organization's row and refuses.
     */
    @Test
    void theScopedPoolCannotSeeTheOtherHoldersRowTheGuardAnswersFrom() {

        // given: the tenant-discovery pool itself carries no app.current_org GUC. current_setting(..., true)
        // returns SQL NULL for an unset GUC, which JdbcClient's optional() collapses to Optional.empty().
        assertThat(discoveryJdbc.sql("SELECT current_setting('app.current_org', true)").query(String.class).optional())
                .isEmpty();

        // when: alias-holder-a is the actively scoped Organization for this thread ...
        var visibleToTheScopedPool = OrganizationScope.runAs("alias-holder-a",
                () -> scopedJdbc.queryForObject("SELECT count(*) FROM sso_connection WHERE keycloak_idp_alias = :alias",
                        Map.of("alias", SHARED_ALIAS), Long.class));

        // then: ... the scoped pool sees only its own holder of the shared alias ...
        assertThat(visibleToTheScopedPool).isEqualTo(1L);

        // ... yet the guard, from inside that same scope, still finds the other one. The code is asserted rather than
        // only the exception type: a blind guard throws too, and reading that as this refusal is a wrong-reason pass.
        assertThatThrownBy(() -> OrganizationScope.runAs("alias-holder-a", () -> guard.requireSoleHolder(SHARED_ALIAS)))
                .isInstanceOf(ConflictException.class).hasFieldOrPropertyWithValue("code", "SSO_ALIAS_SHARED");
    }

    /**
     * The one failure this guard used to resolve to "sole holder", silently. A missing grant makes the query throw and
     * fail closed on its own; a policy that is present but does not match makes it succeed and return nothing, which
     * read as zero other holders and waved the ambiguous write straight through - the exact state the falsification run
     * for this class produced. Dropping the V79 policy for the duration reproduces it against the real role.
     *
     * <p>
     * The alias asked about is the shared one, so a blind guard would answer with the most dangerous possible verdict.
     * The policy is restored in a finally block, so no other method in this class depends on the order it runs in.
     */
    @Test
    void aGuardThatCanSeeNothingRefusesInsteadOfReportingASoleHolder() throws Exception {

        // given: the V79 SELECT policy is gone, so axonia_communication_read sees no rows and no error either
        asSuperuser("DROP POLICY communication_read ON public.sso_connection");
        try {
            // when/then: zero holders is impossible for an alias the caller owns a row for, so it is read as blind
            assertThatThrownBy(
                    () -> OrganizationScope.runAs("alias-holder-a", () -> guard.requireSoleHolder(SHARED_ALIAS)))
                    .isInstanceOf(ConflictException.class)
                    .hasFieldOrPropertyWithValue("code", "SSO_ALIAS_UNVERIFIABLE");
        } finally {
            asSuperuser("CREATE POLICY communication_read ON public.sso_connection "
                    + "FOR SELECT TO axonia_communication_read USING (true)");
        }
    }

    private static void asSuperuser(String sql) throws Exception {

        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
