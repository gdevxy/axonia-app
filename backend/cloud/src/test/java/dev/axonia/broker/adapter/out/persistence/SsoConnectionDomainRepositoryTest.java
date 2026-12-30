package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.JdbcTestSupport;
import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.RouteTestUpdate;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.SsoProtocol;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs against the real table because what {@link SsoConnectionDomainRepository#stampRouteTestResult} guarantees is a
 * storage fact: the verdict lands on exactly the route row the alias names, and on nothing else - not the sibling
 * route, not the connection's own {@code last_test_*} columns, not another Organization's row on the same alias.
 */
class SsoConnectionDomainRepositoryTest extends JdbcTestSupport {

    private static final Instant NOW = Instant.parse("2026-09-09T12:00:00Z");
    private static final String ORG = "route-acme";
    private static final String BASE_ALIAS = "route-acme-entra";
    private static final String DERIVED_ALIAS = "route-acme-entra--eu-acme-example";

    @Autowired
    private SsoConnectionDomainRepository sut;

    @Autowired
    private SsoConnectionRepository connections;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    private Long connectionId;
    private Long baseRowId;
    private Long derivedRowId;

    @BeforeEach
    void setUp() {

        connectionId = connections.save(connection(ORG, "Acme Entra", BASE_ALIAS)).getId();
        baseRowId = sut.save(row(connectionId, ORG, "acme.example", BASE_ALIAS)).getId();
        derivedRowId = sut.save(row(connectionId, ORG, "eu.acme.example", DERIVED_ALIAS)).getId();
    }

    @Test
    void stampRouteTestResult_writesTheVerdictOntoTheRouteRowAlone() {

        // when
        sut.stampRouteTestResult(
                RouteTestUpdate.builder().organizationId(ORG).keycloakIdpAlias(DERIVED_ALIAS)
                        .outcome(ConnectionTestOutcome.FAILED).detail(ConnectionTestFailure.ACCESS_DENIED).build(),
                NOW);

        // then - the named route carries it
        var stamped = sut.findById(derivedRowId).orElseThrow();
        assertThat(stamped.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(stamped.getLastTestDetail()).isEqualTo(ConnectionTestFailure.ACCESS_DENIED.name());
        assertThat(stamped.getLastTestAt()).isEqualTo(NOW);

        // and neither the sibling route nor the connection's own proof moved
        var sibling = sut.findById(baseRowId).orElseThrow();
        assertThat(sibling.getLastTestOutcome()).isNull();
        assertThat(sibling.getLastTestAt()).isNull();
        var connection = connections.findById(connectionId).orElseThrow();
        assertThat(connection.getLastTestOutcome()).isNull();
        assertThat(connection.getLastTestAt()).isNull();
    }

    @Test
    void stampRouteTestResult_aPassClearsAnEarlierFailuresDetail() {

        // given
        sut.stampRouteTestResult(
                RouteTestUpdate.builder().organizationId(ORG).keycloakIdpAlias(DERIVED_ALIAS)
                        .outcome(ConnectionTestOutcome.FAILED).detail(ConnectionTestFailure.ACCESS_DENIED).build(),
                NOW);

        // when
        sut.stampRouteTestResult(RouteTestUpdate.builder().organizationId(ORG).keycloakIdpAlias(DERIVED_ALIAS)
                .outcome(ConnectionTestOutcome.PASSED).detail(null).build(), NOW.plusSeconds(60));

        // then
        var stamped = sut.findById(derivedRowId).orElseThrow();
        assertThat(stamped.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stamped.getLastTestDetail()).isNull();
        assertThat(stamped.getLastTestAt()).isEqualTo(NOW.plusSeconds(60));
    }

    /** A test verdict is not an edit the administrator made, exactly as {@code stampTestResult} decides. */
    @Test
    void stampRouteTestResult_leavesTheRowsVersionAlone() {

        // given
        var before = sut.findById(derivedRowId).orElseThrow().getVersion();

        // when
        sut.stampRouteTestResult(RouteTestUpdate.builder().organizationId(ORG).keycloakIdpAlias(DERIVED_ALIAS)
                .outcome(ConnectionTestOutcome.PASSED).build(), NOW);

        // then
        assertThat(sut.findById(derivedRowId).orElseThrow().getVersion()).isEqualTo(before);
    }

    /**
     * A bare alias is realm-global and no unique index exists on {@code keycloak_idp_alias} (V86 records why), so the
     * Organization is part of the address. Two rows on one alias in two Organizations stay two separate verdicts.
     */
    @Test
    void stampRouteTestResult_matchesNoRowInAnotherOrganization() {

        // given - another Organization holding the same alias on a route of its own
        var globex = connections.save(connection("route-globex", "Globex Entra", "route-globex-entra")).getId();
        var globexRowId = sut.save(row(globex, "route-globex", "eu.globex.example", DERIVED_ALIAS)).getId();

        // when
        sut.stampRouteTestResult(RouteTestUpdate.builder().organizationId(ORG).keycloakIdpAlias(DERIVED_ALIAS)
                .outcome(ConnectionTestOutcome.PASSED).build(), NOW);

        // then
        assertThat(sut.findById(derivedRowId).orElseThrow().getLastTestOutcome())
                .isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(sut.findById(globexRowId).orElseThrow().getLastTestOutcome()).isNull();
    }

    /** Same guard {@code ConnectionTestTicketsTest} keeps over {@code sso_connection.last_test_outcome}. */
    @Test
    void everyOutcomeFitsTheRouteColumnThatStoresIt() {

        var width = jdbc.queryForObject(
                "SELECT character_maximum_length FROM information_schema.columns WHERE table_schema = 'public' "
                        + "AND table_name = 'sso_connection_domain' AND column_name = 'last_test_outcome'",
                Map.of(), Integer.class);

        assertThat(ConnectionTestOutcome.values())
                .allSatisfy(outcome -> assertThat(outcome.name()).hasSizeLessThanOrEqualTo(width));
    }

    private static SsoConnectionEntity connection(String organizationId, String displayName, String alias) {

        return SsoConnectionEntity.builder().organizationId(organizationId).protocol(SsoProtocol.OIDC.name())
                .displayName(displayName).status(SsoConnectionStatus.ENABLED.name())
                .emailDomains("acme.example,eu.acme.example").keycloakIdpAlias(alias).build();
    }

    private static SsoConnectionDomainEntity row(Long connectionId, String organizationId, String domain,
            String alias) {

        return SsoConnectionDomainEntity.builder().ssoConnectionId(connectionId).organizationId(organizationId)
                .domain(domain).keycloakIdpAlias(alias).build();
    }
}
