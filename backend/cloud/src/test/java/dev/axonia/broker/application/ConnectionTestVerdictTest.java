package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionDomainStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionStore;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionDomainEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionDomainRepository;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionRepository;
import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.ConnectionTestTickets.RedeemedTicket;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs against the real table, because what this class writes is the point of it: the verdict columns, the stamp that
 * follows a pass, and the connection those land on - which is the one the ticket named and never the one the caller
 * mentioned.
 *
 * <p>
 * The decoder is a fake rather than a real one over a test key pair. Nothing here is asserting how a signature is
 * checked - Spring's decoder does that, and {@code BrokerLoginIntegrationTest} exercises the real realm end to end -
 * only that a token which does not verify is a failed test rather than a failed request, and that a token which does
 * verify still has to name this connection.
 */
class ConnectionTestVerdictTest extends BrokerJdbcTestSupport {

    @Autowired
    private JdbcSsoConnectionStore ssoConnectionStore;

    @Autowired
    private JdbcSsoConnectionDomainStore ssoConnectionDomainStore;

    private static final Instant NOW = Instant.parse("2026-09-05T11:30:00Z");
    private static final Instant EARLIER = Instant.parse("2026-09-01T09:00:00Z");
    private static final String ORG = "verdict-acme";
    private static final String BASE_ALIAS = "verdict-acme-entra";
    private static final String DOMAIN_ALIAS = "verdict-acme-entra-eu";
    private static final String TENANT = "11111111-2222-3333-4444-555555555555";
    private static final String OTHER_TENANT = "66666666-7777-8888-9999-000000000000";
    private static final String SAML_TENANT = "33333333-3333-3333-3333-333333333333";

    @Autowired
    private SsoConnectionRepository connections;

    @Autowired
    private SsoConnectionDomainRepository routes;

    /** Every token this test hands out, by its own opaque value. Anything else is not signed by the realm. */
    private final Map<String, Jwt> signed = new HashMap<>();

    private ConnectionTestVerdict verdict;
    private Long connectionId;

    @BeforeEach
    void setUp() {

        var clock = Clock.fixed(NOW, ZoneOffset.UTC);
        JwtDecoder decoder = token -> Optional.ofNullable(signed.get(token))
                .orElseThrow(() -> new BadJwtException("not signed by this realm"));
        verdict = new ConnectionTestVerdict(ssoConnectionStore, ssoConnectionDomainStore,
                new EntraTenantProof(ssoConnectionStore, ssoConnectionDomainStore, clock), decoder, clock);
        connectionId = connections.save(entraConnection(BASE_ALIAS)).getId();
    }

    @Test
    void passesWhenTheTokenNamesTheConnectionUnderTest() {

        verdict.record(ticket(), brokeredBy(BASE_ALIAS, TENANT), null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stored.getLastTestDetail()).isNull();
        assertThat(stored.getLastTestAt()).isEqualTo(NOW);
    }

    /**
     * A pass is what proves the tenant: it is the sign-in Microsoft authenticated, arriving through this connection.
     */
    @Test
    void stampsTheTenantAPassingTestProved() {

        verdict.record(ticket(), brokeredBy(BASE_ALIAS, TENANT), null);

        assertThat(connections.findById(connectionId).orElseThrow().getTenantProvedAt()).isEqualTo(NOW);
    }

    /**
     * A connection with a proved domain routes on a per-domain alias of its own, and a member signing in on that domain
     * arrives carrying it rather than the base alias. That sign-in still names this connection, so it is not
     * {@code NOT_THIS_CONNECTION} - but it proves nothing about the base alias's own reply URL, and a base-alias ticket
     * is a test of exactly that. The verdict is a failure on the connection's row, naming the route mismatch.
     */
    @Test
    void refusesABaseAliasTicketSpentBySignInThroughADerivedAlias() {

        var routeId = routeRow();

        verdict.record(ticket(), brokeredBy(DOMAIN_ALIAS, TENANT), null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(stored.getLastTestDetail()).isEqualTo(ConnectionTestFailure.NOT_THIS_ROUTE.name());
        assertThat(routes.findById(routeId).orElseThrow().getLastTestOutcome()).isNull();
    }

    // ── a derived alias is stamped on its own row ──────────────────────────────

    /**
     * The base alias's proof is the connection's own test; a derived alias's is its route row's. A pass through the
     * derived alias lands on that row and leaves the connection's three columns exactly as they were, so a connection
     * whose first domain was never tested does not turn green because its second one was.
     */
    @Test
    void stampsADerivedRouteOnItsOwnRowAndLeavesTheConnectionAlone() {

        var routeId = routeRow();
        connections.stampTestResult(ConnectionTestUpdate.builder().organizationId(ORG).connectionId(connectionId)
                .outcome(ConnectionTestOutcome.PASSED).build(), EARLIER);

        verdict.record(routeTicket(), brokeredBy(DOMAIN_ALIAS, TENANT), null);

        var route = routes.findById(routeId).orElseThrow();
        assertThat(route.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(route.getLastTestDetail()).isNull();
        assertThat(route.getLastTestAt()).isEqualTo(NOW);
        var connection = connections.findById(connectionId).orElseThrow();
        assertThat(connection.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(connection.getLastTestAt()).isEqualTo(EARLIER);
    }

    /**
     * A ticket naming a connection that no longer exists stamps nothing anywhere. The connection row is the only place
     * the base alias is written down, so once it is gone a base alias cannot be told from a derived one - and treating
     * it as derived would send the verdict to the route table, where the base alias's own backfilled row is waiting to
     * receive it.
     */
    @Test
    void stampsNoRouteWhenTheTicketsConnectionIsGone() {

        routes.save(SsoConnectionDomainEntity.builder().ssoConnectionId(connectionId).organizationId(ORG)
                .domain("acme.example").keycloakIdpAlias(BASE_ALIAS).build());
        var gone = connections.save(entraConnection("verdict-acme-gone", OTHER_TENANT)).getId();
        connections.deleteById(gone);

        verdict.record(new RedeemedTicket(ORG, gone, BASE_ALIAS), brokeredBy(BASE_ALIAS, TENANT), null);

        assertThat(routes.findByOrganizationId(ORG)).isNotEmpty()
                .allSatisfy(route -> assertThat(route.getLastTestOutcome()).isNull());
    }

    /** Tenant proof is recorded on either path: the sign-in was Microsoft's word about this connection's directory. */
    @Test
    void aDerivedRoutePassStillStampsTheTenantItProved() {

        routeRow();

        verdict.record(routeTicket(), brokeredBy(DOMAIN_ALIAS, TENANT), null);

        assertThat(connections.findById(connectionId).orElseThrow().getTenantProvedAt()).isEqualTo(NOW);
    }

    /**
     * The mirror image of {@link #refusesABaseAliasTicketSpentBySignInThroughADerivedAlias}: the token names this
     * connection through its base alias, but the ticket asked about the second domain's route, whose reply URL that
     * sign-in never touched. Measured 2026-09-09: that is exactly the route Entra refused with AADSTS50011 while its
     * row read "Routing sign-in".
     */
    @Test
    void refusesADerivedAliasTicketSpentBySignInThroughTheBaseAlias() {

        var routeId = routeRow();

        verdict.record(routeTicket(), brokeredBy(BASE_ALIAS, TENANT), null);

        var route = routes.findById(routeId).orElseThrow();
        assertThat(route.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(route.getLastTestDetail()).isEqualTo(ConnectionTestFailure.NOT_THIS_ROUTE.name());
        assertThat(connections.findById(connectionId).orElseThrow().getLastTestOutcome()).isNull();
    }

    /** Every failure road ends on the row the ticket named, the no-token one included. */
    @Test
    void recordsANoTokenFailureOnTheRouteTheTicketNamed() {

        var routeId = routeRow();

        verdict.record(routeTicket(), null, "access_denied");

        assertThat(routes.findById(routeId).orElseThrow().getLastTestDetail())
                .isEqualTo(ConnectionTestFailure.ACCESS_DENIED.name());
        assertThat(connections.findById(connectionId).orElseThrow().getLastTestOutcome()).isNull();
    }

    /** The tenant check applies on the derived path too: a route that proved no directory is not a passing route. */
    @Test
    void refusesADerivedRoutePassWhenAnEntraSignInProvedNoTenant() {

        var routeId = routeRow();

        verdict.record(routeTicket(), brokeredWithNoTenantClaim(DOMAIN_ALIAS), null);

        var route = routes.findById(routeId).orElseThrow();
        assertThat(route.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(route.getLastTestDetail()).isEqualTo(ConnectionTestFailure.TENANT_NOT_PROVED.name());
    }

    @Test
    void leavesTheRouteRowsVersionAlone() {

        var routeId = routeRow();
        var before = routes.findById(routeId).orElseThrow().getVersion();

        verdict.record(routeTicket(), brokeredBy(DOMAIN_ALIAS, TENANT), null);

        assertThat(routes.findById(routeId).orElseThrow().getVersion()).isEqualTo(before);
    }

    /**
     * The post-backfill normal state: every connection's base alias also has a route row of its own, so a base-alias
     * ticket must never be mistaken for a derived one just because a route row with that same alias exists. Reading the
     * alias off the connection row is what keeps {@link SsoConnectionDomainRepository#stampRouteTestResult} from ever
     * being called with the base alias.
     */
    @Test
    void stampsTheConnectionWhenABaseAliasRouteRowAlsoExists() {

        routes.save(SsoConnectionDomainEntity.builder().ssoConnectionId(connectionId).organizationId(ORG)
                .domain("acme.example").keycloakIdpAlias(BASE_ALIAS).build());

        verdict.record(ticket(), brokeredBy(BASE_ALIAS, TENANT), null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stored.getLastTestAt()).isEqualTo(NOW);
        var baseRoute = routes.findByOrganizationIdAndKeycloakIdpAlias(ORG, BASE_ALIAS).orElseThrow();
        assertThat(baseRoute.getLastTestOutcome()).isNull();
        assertThat(baseRoute.getLastTestAt()).isNull();
    }

    /**
     * The measured false pass, and the reason a verified signature is not enough on its own. Keycloak 26.7.3 answers a
     * browser that already holds a realm session from the {@code Cookie} authenticator before
     * {@code Identity Provider Redirector} runs, ignores {@code kc_idp_hint} entirely, and hands back a validly signed
     * token for the administrator themselves - one that carries no {@code identity_provider} claim at all. Recording
     * that as a pass would stamp directory ownership on a sign-in that never reached the provider.
     */
    @Test
    void refusesAValidTokenFromASignInThatNeverReachedTheProvider() {

        verdict.record(ticket(), signedWith(Jwt.withTokenValue("own-session").header("alg", "RS256").subject("admin")),
                null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(stored.getLastTestDetail()).isEqualTo(ConnectionTestFailure.NOT_THIS_CONNECTION.name());
        assertThat(stored.getTenantProvedAt()).isNull();
    }

    /** The verdict lands on the connection the ticket named, and on no other row of the Organization's. */
    @Test
    void refusesATokenBrokeredByAnotherConnectionAndLeavesThatConnectionAlone() {

        var other = connections.save(entraConnection("verdict-acme-okta", OTHER_TENANT)).getId();

        verdict.record(ticket(), brokeredBy("verdict-acme-okta", TENANT), null);

        assertThat(connections.findById(connectionId).orElseThrow().getLastTestDetail())
                .isEqualTo(ConnectionTestFailure.NOT_THIS_CONNECTION.name());
        assertThat(connections.findById(other).orElseThrow().getLastTestOutcome()).isNull();
    }

    @Test
    void refusesATokenTheRealmDidNotSign() {

        verdict.record(ticket(), "eyJ-forged", null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(stored.getLastTestDetail()).isEqualTo(ConnectionTestFailure.TOKEN_NOT_VERIFIED.name());
    }

    @Test
    void recordsWhatTheBrowserReportedWhenNoTokenCameBack() {

        verdict.record(ticket(), null, "different_user_authenticated");

        assertThat(connections.findById(connectionId).orElseThrow().getLastTestDetail())
                .isEqualTo(ConnectionTestFailure.SESSION_ALREADY_HELD.name());
    }

    /**
     * {@code last_test_detail} is declared non-personal under ADR-0017, and {@code PersonalDataFootprintTest} reads
     * {@code information_schema}, so it can never see what a row put there. This is the assertion that holds that
     * declaration true against the one input that would break it.
     */
    @Test
    void neverStoresTheProvidersOwnWordsInTheDetailColumn() {

        verdict.record(ticket(), null, "You are already authenticated as different user 'alice' in this session.");

        assertThat(connections.findById(connectionId).orElseThrow().getLastTestDetail())
                .isEqualTo(ConnectionTestFailure.PROVIDER_ERROR.name()).doesNotContain("alice");
    }

    @Test
    void clearsAnEarlierFailuresDetailOnceATestPasses() {

        verdict.record(ticket(), null, "access_denied");
        verdict.record(ticket(), brokeredBy(BASE_ALIAS, TENANT), null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stored.getLastTestDetail()).isNull();
    }

    /**
     * A test verdict is not an edit the administrator made, so it leaves {@code version} alone - which is also what
     * keeps it from failing against a connection update running in another tab, on a write whose ticket is spent and
     * cannot be presented again.
     */
    @Test
    void leavesTheRowsVersionAlone() {

        var before = connections.findById(connectionId).orElseThrow().getVersion();

        verdict.record(ticket(), brokeredBy(BASE_ALIAS, TENANT), null);

        assertThat(connections.findById(connectionId).orElseThrow().getVersion()).isEqualTo(before);
    }

    // ── a pass has to mean the tenant was really proved ────────────────────────

    /**
     * The other half of R3, and the one a green console hides. The {@code entra-tid-importer} is reconciled onto the
     * identity provider by each credentialed save, so a connection last saved before the importer existed for its
     * protocol is still carrying none: the sign-in works, the token arrives with no {@code entra_tid}, and
     * {@code recordProofFromSignIn} no-ops. A pass here would tell the administrator the connection is fine while Graph
     * stays off and no email domain can ever be vouched for, with nothing on screen saying why.
     */
    @Test
    void refusesAPassWhenAnEntraSignInProvedNoTenant() {

        verdict.record(ticket(), brokeredWithNoTenantClaim(BASE_ALIAS), null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(stored.getLastTestDetail()).isEqualTo(ConnectionTestFailure.TENANT_NOT_PROVED.name());
        assertThat(stored.getTenantProvedAt()).isNull();
    }

    /** A token naming some other directory proves this connection's no more than a missing claim does. */
    @Test
    void refusesAPassWhenTheTokenNamesADifferentDirectory() {

        verdict.record(ticket(), brokeredBy(BASE_ALIAS, OTHER_TENANT), null);

        assertThat(connections.findById(connectionId).orElseThrow().getLastTestDetail())
                .isEqualTo(ConnectionTestFailure.TENANT_NOT_PROVED.name());
    }

    /** Over SAML on Microsoft's downloaded keys the sign-in is supposed to prove the directory, exactly as OIDC. */
    @Test
    void refusesAPassWhenASamlSignInOnMicrosoftsKeysProvedNoTenant() {

        var saml = connections.save(entraSamlConnection("verdict-acme-saml", SAML_TENANT, SamlTrustRoot.DESCRIPTOR_URL))
                .getId();

        verdict.record(new RedeemedTicket(ORG, saml, "verdict-acme-saml"),
                brokeredWithNoTenantClaim("verdict-acme-saml"), null);

        var stored = connections.findById(saml).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(stored.getLastTestDetail()).isEqualTo(ConnectionTestFailure.TENANT_NOT_PROVED.name());
    }

    @Test
    void passesAndStampsASamlSignInOnMicrosoftsKeysThatProvedTheTenant() {

        var saml = connections.save(entraSamlConnection("verdict-acme-saml", SAML_TENANT, SamlTrustRoot.DESCRIPTOR_URL))
                .getId();

        verdict.record(new RedeemedTicket(ORG, saml, "verdict-acme-saml"), brokeredBy("verdict-acme-saml", SAML_TENANT),
                null);

        var stored = connections.findById(saml).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stored.getTenantProvedAt()).isNotNull();
    }

    /** On a pasted certificate nothing is expected to be proved, so the test keeps passing as it always has. */
    @Test
    void passesASamlSignInOnAPastedCertificateWithoutExpectingAProof() {

        var saml = connections
                .save(entraSamlConnection("verdict-acme-saml", SAML_TENANT, SamlTrustRoot.PASTED_CERTIFICATE)).getId();

        verdict.record(new RedeemedTicket(ORG, saml, "verdict-acme-saml"),
                brokeredWithNoTenantClaim("verdict-acme-saml"), null);

        var stored = connections.findById(saml).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stored.getTenantProvedAt()).isNull();
    }

    /**
     * The blank-directory diagnosis reaches a SAML row on Microsoft's downloaded keys exactly as it does an OIDC one.
     */
    @Test
    void blamesTheConnectionRatherThanTheRealmForABlankDirectorySaml() {

        var unnamed = connections
                .save(entraSamlConnection("verdict-acme-saml-unnamed", "   ", SamlTrustRoot.DESCRIPTOR_URL)).getId();

        verdict.record(new RedeemedTicket(ORG, unnamed, "verdict-acme-saml-unnamed"),
                brokeredBy("verdict-acme-saml-unnamed", SAML_TENANT), null);

        var stored = connections.findById(unnamed).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(stored.getLastTestDetail()).isEqualTo(ConnectionTestFailure.NO_TENANT_NAMED.name());
        assertThat(stored.getTenantProvedAt()).isNull();
    }

    /**
     * An Entra connection carrying no directory id fails every test there will ever be, because nothing can agree with
     * a value that names nothing - and the V9 backfill really does produce {@code provider=ENTRA} with no tenant, as
     * {@link EntraTenantGuard#validatedTenantForUpdate} records. The verdict is right and {@code TENANT_NOT_PROVED}'s
     * diagnosis would not be: it names a broker mapper in a realm the administrator cannot inspect, when the empty
     * field is on the connection in front of them.
     */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"   "})
    void blamesTheConnectionRatherThanTheRealmWhenItNamesNoDirectory(String storedTenant) {

        var unnamed = connections.save(entraConnection("verdict-acme-unnamed", storedTenant)).getId();

        verdict.record(new RedeemedTicket(ORG, unnamed, "verdict-acme-unnamed"),
                brokeredBy("verdict-acme-unnamed", TENANT), null);

        var stored = connections.findById(unnamed).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
        assertThat(stored.getLastTestDetail()).isEqualTo(ConnectionTestFailure.NO_TENANT_NAMED.name());
        assertThat(stored.getTenantProvedAt()).isNull();
    }

    /**
     * "It did not write" and "it is not proved" are different facts. A connection proved by an earlier sign-in is
     * already stamped, so {@code recordProofFromSignIn} deliberately writes nothing for it - reading that as a failure
     * would fail every re-test of a working connection.
     */
    @Test
    void passesAConnectionAnEarlierSignInAlreadyProved() {

        verdict.record(ticket(), brokeredBy(BASE_ALIAS, TENANT), null);

        verdict.record(ticket(), brokeredWithNoTenantClaim(BASE_ALIAS), null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stored.getLastTestDetail()).isNull();
    }

    /** A connection that federates something other than Entra proves no directory, and is not failed for it. */
    @Test
    void passesAConnectionWhoseSignInWasNeverGoingToProveADirectory() {

        var okta = connections.save(SsoConnectionEntity.builder().organizationId(ORG).protocol(SsoProtocol.OIDC.name())
                .displayName("Acme Okta").status(SsoConnectionStatus.ENABLED.name()).emailDomains("acme.example")
                .keycloakIdpAlias("verdict-acme-okta-idp").provider(IdpProvider.GENERIC_OIDC.name()).build()).getId();

        verdict.record(new RedeemedTicket(ORG, okta, "verdict-acme-okta-idp"),
                brokeredWithNoTenantClaim("verdict-acme-okta-idp"), null);

        var stored = connections.findById(okta).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stored.getTenantProvedAt()).isNull();
    }

    /**
     * A bare alias is realm-global, and {@code V79__grant_sso_alias_holder_read.sql} records that legacy rows can hold
     * the same one in two Organizations at once with no migration able to remove them. A token from the other
     * Organization's sign-in through that name resolves perfectly well in this one, and must not report a connection
     * nobody signed in through as working.
     */
    @Test
    void refusesATokenFromAnotherOrganizationsSignInThroughTheSameAlias() {

        var elsewhere = signedWith(Jwt.withTokenValue("x").header("alg", "RS256").claim("identity_provider", BASE_ALIAS)
                .claim("entra_tid", TENANT).claim("org", "verdict-globex"));

        verdict.record(ticket(), elsewhere, null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestDetail()).isEqualTo(ConnectionTestFailure.NOT_THIS_CONNECTION.name());
        assertThat(stored.getTenantProvedAt()).isNull();
    }

    /**
     * The other arm of that rule, and the one a green suite hid: whether the {@code org} claim is emitted at all is
     * realm configuration the administrator cannot see, so refusing on its absence would fail a connection that works.
     * Absent is tolerated; only a claim that is present and names somebody else is a mismatch.
     */
    @Test
    void passesASignInWhoseTokenCarriesNoOrganizationClaimAtAll() {

        verdict.record(ticket(), signedWith(brokeredAnonymously(BASE_ALIAS).claim("entra_tid", TENANT)), null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stored.getLastTestDetail()).isNull();
    }

    /**
     * A mapper emitting an empty string is that same absence spelled differently, and
     * {@code CurrentToken.resolvedOrganization} already reads it as absent everywhere else. Comparing it as a value
     * would make it disagree with every Organization there is, turning a passing test into NOT_THIS_CONNECTION.
     */
    @Test
    void passesASignInWhoseOrganizationClaimIsBlank() {

        var blank = brokeredAnonymously(BASE_ALIAS).claim("org", "   ").claim("entra_tid", TENANT);

        verdict.record(ticket(), signedWith(blank), null);

        var stored = connections.findById(connectionId).orElseThrow();
        assertThat(stored.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.PASSED.name());
        assertThat(stored.getLastTestDetail()).isNull();
    }

    private RedeemedTicket ticket() {

        return new RedeemedTicket(ORG, connectionId, BASE_ALIAS);
    }

    private RedeemedTicket routeTicket() {

        return new RedeemedTicket(ORG, connectionId, DOMAIN_ALIAS);
    }

    /** The connection's second domain, on the alias {@code SsoAliases.forDomain} would derive for it. */
    private Long routeRow() {

        return routes.save(SsoConnectionDomainEntity.builder().ssoConnectionId(connectionId).organizationId(ORG)
                .domain("eu.acme.example").keycloakIdpAlias(DOMAIN_ALIAS).build()).getId();
    }

    /** A realm token from a sign-in this Organization brokered through {@code alias}, carrying the directory it saw. */
    private String brokeredBy(String alias, String tenantId) {

        return signedWith(brokered(alias).claim("entra_tid", tenantId));
    }

    /** The same sign-in with no {@code entra_tid} at all: what an unprovisioned broker mapper produces. */
    private String brokeredWithNoTenantClaim(String alias) {

        return signedWith(brokered(alias));
    }

    private static Jwt.Builder brokered(String alias) {

        return brokeredAnonymously(alias).claim("org", ORG);
    }

    /** The same sign-in from a realm whose Organization mapper says nothing, which the caller does not choose. */
    private static Jwt.Builder brokeredAnonymously(String alias) {

        return Jwt.withTokenValue("brokered").header("alg", "RS256").claim("identity_provider", alias);
    }

    /**
     * Registers a token with the fake decoder and returns the value a caller would present. The value is generated
     * rather than taken from the builder, so two tokens differing only in their claims cannot collide in one test.
     */
    private String signedWith(Jwt.Builder token) {

        var jwt = token.tokenValue("test-token-" + signed.size()).build();
        signed.put(jwt.getTokenValue(), jwt);
        return jwt.getTokenValue();
    }

    private static SsoConnectionEntity entraConnection(String alias) {

        return entraConnection(alias, TENANT);
    }

    /** A tenant is claimed by at most one connection platform-wide, so a second row needs a directory of its own. */
    private static SsoConnectionEntity entraConnection(String alias, String tenantId) {

        return SsoConnectionEntity.builder().organizationId(ORG).protocol(SsoProtocol.OIDC.name())
                .displayName("Acme Entra").status(SsoConnectionStatus.ENABLED.name()).emailDomains("acme.example")
                .keycloakIdpAlias(alias).provider(IdpProvider.ENTRA.name()).aadTenantId(tenantId).build();
    }

    /**
     * A tenant is claimed by at most one connection platform-wide, so a SAML row that names one needs one of its own.
     */
    private static SsoConnectionEntity entraSamlConnection(String alias, String tenantId, SamlTrustRoot root) {

        return SsoConnectionEntity.builder().organizationId(ORG).protocol(SsoProtocol.SAML.name())
                .displayName("Acme Entra SAML").status(SsoConnectionStatus.ENABLED.name()).emailDomains("acme.example")
                .keycloakIdpAlias(alias).provider(IdpProvider.ENTRA.name()).aadTenantId(tenantId)
                .samlTrustRoot(root.name()).build();
    }
}
