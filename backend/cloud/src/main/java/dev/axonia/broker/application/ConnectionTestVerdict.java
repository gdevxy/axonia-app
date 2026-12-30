package dev.axonia.broker.application;

import java.time.Clock;
import java.util.Optional;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.application.ConnectionTestTickets.RedeemedTicket;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * What a brokered sign-in test found, written against the connection the ticket named.
 *
 * <p>
 * A component of its own rather than three more methods on {@code SsoConnectionService}, for three reasons that each
 * stand alone. It stamps, so it needs a {@link Clock}, and that service injects none and reads {@code Instant.now()}
 * inline - which nothing new in this codebase may do. It runs with no Organization in scope, because the caller is
 * unauthenticated, so every write has to sit inside {@link OrganizationScope#runAs} and that call must wrap the
 * transactional entry point rather than sit inside one. And the service is already at the top of its complexity budget.
 *
 * <p>
 * {@link #record} therefore carries no {@code @Transactional} of its own: the annotation would open the transaction
 * <em>around</em> {@code runAs}, {@code app.current_org} is chosen when a transaction acquires its connection, and
 * Postgres would then reject the row. Each write below is a single statement, or a bean of its own whose transaction
 * begins inside the scope.
 *
 * <p>
 * <strong>A pass rests on the token naming the connection under test, not on the token verifying.</strong> That is not
 * a belt-and-braces check. Measured against Keycloak 26.7.3 on 2026-09-05: without {@code prompt=login}, a browser that
 * already holds a realm session is answered by the {@code Cookie} authenticator before {@code Identity Provider
 * Redirector} ever runs, the {@code kc_idp_hint} is ignored entirely, and the administrator is handed a validly signed
 * realm token for themselves in one hop, having never contacted the provider. It verifies against the JWKS perfectly
 * and carries no {@code identity_provider} claim at all. A pass recorded from it would stamp {@code tenantProvedAt},
 * which decides both Graph access and email-domain ownership, on the strength of a sign-in that never happened.
 *
 * <p>
 * Which connection an alias belongs to is {@link EntraTenantProof#connectionFor}'s answer rather than a second
 * implementation here: a connection routes on its base alias and on one per-domain alias for every routable domain it
 * carries, so comparing the claim to {@code keycloakIdpAlias} alone would fail a genuine test of any connection with a
 * proved domain. The connection under test comes from the ticket and never from the request path, which the
 * unauthenticated caller chooses.
 *
 * <p>
 * <strong>And a pass rests on the token naming the route under test, not only the connection.</strong> Every routed
 * domain is served by an identity provider of its own, consuming assertions at its own endpoint, so a sign-in through
 * the base alias proves nothing about a second domain's reply URL - measured 2026-09-09, that is the route Entra
 * refused with AADSTS50011 while its row read "Routing sign-in". The ticket carries the alias it was minted for, and a
 * token through any other alias of the same connection is {@link ConnectionTestFailure#NOT_THIS_ROUTE}. Tenant proof is
 * recorded before that check, as it always was: the sign-in is still Microsoft's word about this connection's
 * directory, whichever of its routes it came through.
 *
 * <p>
 * <strong>And a pass means the tenant really was proved, on a connection whose sign-in is supposed to prove
 * one.</strong> {@link EntraTenantProof#recordProofFromSignIn} silently records nothing when the token carries no
 * {@code entra_tid}, which is right for a connection {@link EntraTenantProof#expectsATenantProof} answers false for and
 * wrong for one it answers true for: axonia reconciles the {@code entra-tid-importer} broker mapper onto every Entra
 * connection at each save, so a connection last saved before the importer existed for its protocol has never carried
 * it. Without this check the console would show a green passing test while {@code tenantProvedAt} stayed null, Graph
 * stayed off and the directory domain proof stayed unreachable, with nothing on screen saying why. That is the same
 * "PASSED with no stamp" the alias check above refuses, arriving by the other arm. The failure is reported as two
 * reason codes rather than one, because an Entra connection whose {@code aadTenantId} is empty also fails every test
 * forever and the realm is not why - see {@link #whyTheTenantIsUnproved}.
 *
 * <p>
 * Which is also why the verdict is written <em>after</em> the proof rather than before it. The two are separate
 * transactions inside one scope, so an interleaving can always leave one written and not the other - but in this order
 * the only reachable half-state is a stamp with no verdict recorded, which shows the administrator a stale or absent
 * result and never a false green. The opposite order made the failure road end exactly where this class must never
 * leave the console.
 */
@Component
@RequiredArgsConstructor
public class ConnectionTestVerdict {

    /** The alias the caller signed in through. Keycloak sets it; it is not the caller's to choose. */
    private static final String IDENTITY_PROVIDER_CLAIM = "identity_provider";

    /**
     * The directory id the upstream Entra token or assertion carried, imported by the {@code entra-tid-importer} broker
     * mapper.
     */
    private static final String ENTRA_TENANT_CLAIM = "entra_tid";

    /**
     * The Organization the sign-in belongs to. The literal rather than {@code CurrentToken.ORGANIZATION_CLAIM}, which
     * is not visible outside its own package.
     */
    private static final String ORGANIZATION_CLAIM = "org";

    private final SsoConnectionStore repository;
    private final SsoConnectionDomainStore routes;
    private final EntraTenantProof tenantProof;
    private final JwtDecoder jwtDecoder;
    private final Clock clock;

    /**
     * Records one verdict about one connection, in the Organization the spent ticket named.
     *
     * <p>
     * The token is verified against the realm's own signing keys here, and never trusted as claims already parsed by
     * the edge: this write stamps directory ownership, so it rests on a signature rather than on an assertion made by
     * another of our own components.
     */
    public void record(RedeemedTicket redeemed, String token, String reportedFailure) {

        OrganizationScope.runAs(redeemed.organizationId(), () -> stamp(redeemed, token, reportedFailure));
    }

    private void stamp(RedeemedTicket redeemed, String token, String reportedFailure) {

        if (token == null || token.isBlank()) {
            stampVerdict(redeemed, ConnectionTestOutcome.FAILED, ConnectionTestFailure.reportedAs(reportedFailure));
            return;
        }
        var claims = verifiedOrNull(token);
        if (claims == null) {
            stampVerdict(redeemed, ConnectionTestOutcome.FAILED, ConnectionTestFailure.TOKEN_NOT_VERIFIED);
            return;
        }
        var connection = connectionUnderTest(redeemed, claims);
        if (connection.isEmpty()) {
            stampVerdict(redeemed, ConnectionTestOutcome.FAILED, ConnectionTestFailure.NOT_THIS_CONNECTION);
            return;
        }
        var alias = claims.getClaimAsString(IDENTITY_PROVIDER_CLAIM);
        tenantProof.recordProofFromSignIn(redeemed.organizationId(), alias,
                claims.getClaimAsString(ENTRA_TENANT_CLAIM));
        if (!redeemed.alias().equals(alias)) {
            stampVerdict(redeemed, ConnectionTestOutcome.FAILED, ConnectionTestFailure.NOT_THIS_ROUTE);
            return;
        }
        if (EntraTenantProof.expectsATenantProof(connection.get()) && !tenantIsProved(redeemed)) {
            stampVerdict(redeemed, ConnectionTestOutcome.FAILED, whyTheTenantIsUnproved(connection.get()));
            return;
        }
        stampVerdict(redeemed, ConnectionTestOutcome.PASSED, null);
    }

    /**
     * Which of the two unproved states the administrator is actually in. A connection naming no directory can never be
     * stamped however well its sign-in goes, so reporting {@link ConnectionTestFailure#TENANT_NOT_PROVED} for it would
     * send them looking for a broker mapper in a realm they cannot see, when the empty field is on their own row.
     *
     * <p>
     * Told apart here rather than by {@link EntraTenantProof#expectsATenantProof}, which must stay true for both: it
     * answers whether a stamp is required for a pass, and both of these connections require one and lack one. What
     * differs is only the diagnosis, and this class is the only caller that has one to give.
     */
    private static ConnectionTestFailure whyTheTenantIsUnproved(SsoConnectionRecord connection) {

        return EntraTenantProof.namesADirectory(connection.getAadTenantId())
                ? ConnectionTestFailure.TENANT_NOT_PROVED
                : ConnectionTestFailure.NO_TENANT_NAMED;
    }

    /**
     * Null rather than an exception for a token that does not verify: an unsigned verdict is a failed test, not a
     * failed request. The caller is a browser at the end of a walk it cannot repeat, so there is nothing useful to
     * report to it and a great deal to record for the administrator.
     */
    private Jwt verifiedOrNull(String token) {

        try {
            return jwtDecoder.decode(token);
        } catch (JwtException notOurs) {
            return null;
        }
    }

    /** The connection this sign-in arrived on, when that is the one the ticket named, and empty otherwise. */
    private Optional<SsoConnectionRecord> connectionUnderTest(RedeemedTicket redeemed, Jwt claims) {

        var alias = claims.getClaimAsString(IDENTITY_PROVIDER_CLAIM);
        if (alias == null || alias.isBlank() || namesAnotherOrganization(redeemed, claims)) {
            return Optional.empty();
        }
        return tenantProof.connectionFor(redeemed.organizationId(), alias)
                .filter(c -> redeemed.connectionId().equals(c.getId()));
    }

    /**
     * A bare alias is realm-global and legacy rows can hold the same one in two Organizations at once - see
     * {@code V79__grant_sso_alias_holder_read.sql}, which records that no migration can remove them. Where that holds,
     * a token from a sign-in through the OTHER Organization's provider of that name resolves perfectly well inside this
     * one, and would report a connection nobody signed in through as working. No false stamp could follow, since
     * {@link EntraTenantProof} still requires the tenant to match, so this is a wrong verdict on a console rather than
     * an escalation - which is exactly the kind of wrong this endpoint exists to stop showing.
     *
     * <p>
     * A token carrying no Organization claim at all is not treated as a mismatch. The claim is what
     * {@code CurrentToken.ORGANIZATION_CLAIM} reads on every other request, so a brokered sign-in that reaches axonia
     * carries it - but it is set by realm configuration, and refusing on its absence would turn a working connection
     * into a FAILED verdict on a realm detail the administrator cannot see. Absent is tolerated; present and
     * disagreeing is not.
     *
     * <p>
     * Blank counts as absent, exactly as {@code CurrentToken.resolvedOrganization} decides it: a mapper configured to
     * emit an empty string is the same realm detail arriving by a different spelling, and reading it as a value would
     * make it disagree with every Organization there is - inventing the false negative the tolerance exists to prevent.
     */
    private static boolean namesAnotherOrganization(RedeemedTicket redeemed, Jwt claims) {

        var organization = claims.getClaimAsString(ORGANIZATION_CLAIM);
        return organization != null && !organization.isBlank() && !organization.equals(redeemed.organizationId());
    }

    /**
     * Whether the connection carries a tenant proof now that this sign-in has been recorded. Read back from the row
     * rather than inferred from the call, because a connection proved by an earlier sign-in is already stamped and
     * {@link EntraTenantProof#recordProofFromSignIn} deliberately writes nothing for it - "it did not write" and "it is
     * not proved" are different facts, and only the second one is a failed test.
     */
    private boolean tenantIsProved(RedeemedTicket redeemed) {

        return repository.findByOrganizationIdAndId(redeemed.organizationId(), redeemed.connectionId())
                .map(SsoConnectionRecord::getTenantProvedAt).isPresent();
    }

    /**
     * The verdict lands where the ticket's alias lives. The base alias's proof is the connection's own three columns,
     * exactly as before this class knew about routes; a derived alias's proof is its route row, addressed by
     * Organization and alias because that is what the ticket carries. Which one the alias is comes off the connection
     * row rather than travelling on the ticket: the base alias is never regenerated, so the row is the one place the
     * answer cannot drift from.
     *
     * <p>
     * A ticket whose connection row is gone stamps nothing at all, rather than falling through to the route branch.
     * That row is the only place the base alias is written down, so without it the two cases cannot be told apart - and
     * reading the absence as "derived" would send a base alias to
     * {@link SsoConnectionDomainStore#stampRouteTestResult}, which addresses rows by Organization and alias and would
     * land the verdict on the base alias's own backfilled route row. Nothing exists to stamp: a connection deleted
     * while its test walk was running has no verdict to carry.
     */
    private void stampVerdict(RedeemedTicket redeemed, ConnectionTestOutcome outcome, ConnectionTestFailure failure) {

        var connection = repository.findByOrganizationIdAndId(redeemed.organizationId(), redeemed.connectionId());
        if (connection.isEmpty()) {
            return;
        }
        var testedAt = clock.instant();
        if (redeemed.alias().equals(connection.get().getKeycloakIdpAlias())) {
            repository.stampTestResult(ConnectionTestUpdate.builder().organizationId(redeemed.organizationId())
                    .connectionId(redeemed.connectionId()).outcome(outcome).detail(failure).build(), testedAt);
            return;
        }
        routes.stampRouteTestResult(RouteTestUpdate.builder().organizationId(redeemed.organizationId())
                .keycloakIdpAlias(redeemed.alias()).outcome(outcome).detail(failure).build(), testedAt);
    }
}
