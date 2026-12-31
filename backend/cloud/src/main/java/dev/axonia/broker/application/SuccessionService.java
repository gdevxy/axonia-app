package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.broker.application.ConnectionRouting.RoutePlanRequest;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRerouteSpec;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.application.port.out.SuccessionLinkStore;
import dev.axonia.broker.domain.ConnectionSuccession;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Declaring, closing and reading back a connection succession: the window in which a customer's members may be
 * recognised by address rather than by upstream subject.
 *
 * <p>
 * <strong>This class holds the backend half of the feature's security argument.</strong> The Keycloak authenticator
 * matches an arriving member by email address, which is an account-takeover primitive on its own. What makes it safe is
 * the second clause of the rule: the candidate must already hold a federated identity on an alias of the
 * <em>predecessor</em> connection, so a succession reaches exactly the accounts that connection already authenticated
 * and nobody else. The authenticator cannot check that the predecessor belongs to the same Organization, because
 * {@code RealmConnections.byAlias} is realm-wide and organization-blind, and it cannot check that a connection is not
 * naming itself either. Both of those rest on {@link #declare}: the predecessor is resolved through
 * {@link SsoConnectionStore#findByOrganizationIdAndId} and never from an id taken at face value, and a connection that
 * names itself is refused. Weaken either and clause 2's javadoc becomes false.
 *
 * <p>
 * Every write re-provisions through {@link IdentityBrokerAdmin#rerouteConnection} rather than {@code upsertConnection},
 * for the reason {@link SsoConnectionService#updateDetails} does: a full upsert composes the provider from the caller's
 * own configuration, and a console holds no client secret, so it would blank the customer's stored credential. Closing
 * re-provisions for a sharper reason still - the authenticator reads the window off the provider and never asks this
 * database anything, so a window that lived only here would be a relaxation still running inside the flow. How far that
 * re-provisioning reaches, and which providers it can miss, is stated in {@link #reprovision} rather than glossed over
 * here.
 *
 * <p>
 * Beside {@link SsoConnectionService} in {@code application}, because {@link DeclaredSuccession} - the one place an
 * alias is allowed to be resolved from a row - is package-private here on purpose, and resolving the predecessor's
 * alias a second way is exactly the duplication that lets the two answers drift.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SuccessionService {

    private final SsoConnectionStore repository;
    private final SsoConnectionDomainStore domainRepository;
    private final SuccessionLinkStore linkRepository;
    private final SuccessionLinks successionLinks;
    private final ConnectionRouting routing;
    private final IdentityBrokerAdmin identityBrokerAdmin;
    private final AuthorizationGate gate;
    private final ClaimsReader claimsReader;
    private final Clock clock;

    /**
     * Records that people arriving through this connection are the people who used to arrive through another of the
     * Organization's, and pushes the window to every one of this connection's identity providers.
     *
     * <p>
     * The four refusals are ordered so that the two carrying the security argument run first, and none of them can be
     * reached past a write: nothing is saved and no broker call is made until all four have passed.
     *
     * <p>
     * Clears {@code successionMatchedTotal}, which is the record that a PREVIOUS migration's match rows have been
     * purged. This is a new migration, so that number no longer describes anything this connection is doing, and
     * leaving it would do two kinds of harm: {@code SuccessionRetentionUnit} treats a non-null total as already purged,
     * so the rows this declaration is about to produce would never be deleted, and the console would print the old
     * migration's count over live rows it says are gone. The only other writer of these columns is {@link #close},
     * which nulls {@code succeeds_connection_id} rather than setting it, and so never starts a migration.
     */
    @Transactional
    public ConnectionSuccession declare(Long connectionId, DeclareSuccessionRequest request) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = claimsReader.read().organizationId();
        var connection = requireOwned(organizationId, connectionId);
        var predecessor = repository.findByOrganizationIdAndId(organizationId, request.predecessorConnectionId())
                .orElseThrow(() -> new ValidationException("SSO_SUCCESSION_PREDECESSOR_UNKNOWN",
                        "no SSO connection " + request.predecessorConnectionId() + " belongs to this organization"));
        refuseSelfSuccession(connection, predecessor);
        refuseCycle(connection, predecessor);
        refuseWindowInThePast(request.closesAt());
        var rewrites = validRewrites(connection, predecessor, request.rewrites());

        writeRewrites(connection, rewrites);
        var declared = repository.save(connection.toBuilder().succeedsConnectionId(predecessor.getId())
                .successionClosesAt(request.closesAt()).successionClosedAt(null).successionMatchedTotal(null).build());
        reprovision(declared, organizationId);
        return successionOf(declared);
    }

    /**
     * Ends the window now, whatever its end date said, and re-provisions so that the three {@code axonia.succeeds*}
     * keys leave Keycloak - from the providers this write reaches, which is not always all of them.
     *
     * <p>
     * <strong>Closing is not absolute.</strong> It reaches the providers of the connection's currently routable domains
     * and no others, so a provider whose domain has stopped being routable since the window was declared keeps all
     * three {@code axonia.succeeds*} keys until the window's original end. {@link #reprovision} names exactly which
     * aliases those are, for how long, and what still bounds them.
     *
     * <p>
     * <strong>It keeps {@code succession_closes_at}.</strong> Only {@code succeeds_connection_id} is nulled, and
     * {@code succession_closed_at} is what says the window is shut - {@link DeclaredSuccession#on} reads that one and
     * answers none whatever the end date says. The end date stops being the window's end and becomes the record of when
     * it would have ended, which is the only thing in the system that can date the residual above: those providers go
     * on matching until exactly that instant, and nulling it would destroy the fact an administrator needs at the
     * moment it starts to matter. It is what the console prints after a close, for the same reason.
     *
     * <p>
     * It deliberately does not delete the {@code sso_succession_link} rows. Those record who the succession recognised
     * and why, and that is a fact about the customer's migration rather than a part of the relaxation: the console goes
     * on listing them, and an administrator undoes an individual match through its own path.
     *
     * <p>
     * A no-op on a connection declaring no succession, closed one included. Closing twice is an ordinary thing for a
     * console to do, and the second call must not re-stamp a date the first one already decided.
     */
    @Transactional
    public void close(Long connectionId) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = claimsReader.read().organizationId();
        var connection = requireOwned(organizationId, connectionId);
        if (connection.getSucceedsConnectionId() == null) {
            return;
        }
        writeRewrites(connection, Map.of());
        var closed = repository
                .save(connection.toBuilder().succeedsConnectionId(null).successionClosedAt(Instant.now(clock)).build());
        reprovision(closed, organizationId);
    }

    /**
     * What the console shows about this connection's succession, and null for the great majority of connections, which
     * have never had one.
     *
     * <p>
     * {@code open} is asked of {@link DeclaredSuccession} rather than judged from the row here, and the two are not the
     * same question. That one is what every path reaching Keycloak passes through, so it also answers no for a window
     * whose predecessor this Organization no longer has and for a connection naming itself - states in which the
     * provider carries no {@code axonia.succeeds*} key and nobody is being matched. A console reading the three columns
     * for itself would call those windows open while the door they describe was shut, which is the one disagreement
     * this view must never produce.
     *
     * <p>
     * A kept {@code successionMatchedTotal} is the count, and the rows are read only when there is none - which is what
     * the lazy {@code requireNonNullElseGet} is for, since once the retention sweep has run there are no rows to count.
     */
    @Transactional(readOnly = true)
    public ConnectionSuccession successionOf(SsoConnectionRecord connection) {

        if (connection.getSucceedsConnectionId() == null && connection.getSuccessionClosedAt() == null) {
            return null;
        }
        var organizationId = connection.getOrganizationId();
        var keptTotal = connection.getSuccessionMatchedTotal();
        var predecessor = connection.getSucceedsConnectionId() == null
                ? null
                : repository.findByOrganizationIdAndId(organizationId, connection.getSucceedsConnectionId())
                        .orElse(null);
        return ConnectionSuccession.builder().predecessorConnectionId(connection.getSucceedsConnectionId())
                .predecessorDisplayName(predecessor == null ? null : predecessor.getDisplayName())
                .closesAt(connection.getSuccessionClosesAt()).closedAt(connection.getSuccessionClosedAt())
                .open(DeclaredSuccession.on(connection, organizationId, repository).isOpenAt(Instant.now(clock)))
                .rewrites(rewritesOf(connection.getId()))
                .matchedCount(Objects.requireNonNullElseGet(keptTotal, () -> linkRepository
                        .countByOrganizationIdAndSsoConnectionId(organizationId, connection.getId())))
                .matchesPurged(keptTotal != null).build();
    }

    /**
     * Who this succession has recognised, most recent match first, whether or not the window is still open: closing
     * ends the matching, not what it decided.
     *
     * <p>
     * The record itself is {@link SuccessionLinks}'. What stays here is the permission and the Organization scope, so
     * that every way into a connection's succession is gated and resolved in exactly one place.
     */
    @Transactional(readOnly = true)
    public Page<SuccessionLinkView> links(Long connectionId, String query, int page, int size) {

        gate.requirePermission(SsoAccess.READ);
        return successionLinks.of(requireOwned(claimsReader.read().organizationId(), connectionId), query, page, size);
    }

    /**
     * Takes one member's arrival back off the account it was joined to. {@link SuccessionLinks#undo} does the work and
     * states the limit it has - the identity link is reversible, the actions taken under it are not.
     */
    @Transactional
    public void undo(Long connectionId, String userId) {

        gate.requirePermission(SsoAccess.WRITE);
        successionLinks.undo(requireOwned(claimsReader.read().organizationId(), connectionId), userId);
    }

    /**
     * Refuses to let a connection an open succession names as its predecessor be stripped of a domain.
     *
     * <p>
     * Removing a domain retires its alias, and {@code KeycloakIdentityBrokerAdapter} deletes the identity provider that
     * alias names, taking every {@code federated_identity} row hanging off it for good. Those rows are the evidence
     * clause 2 matches against, so removing them turns the rest of the customer's tail into new people the next time
     * they sign in - silently, and exactly during the migration this feature exists to carry. Adding a domain is fine;
     * only losing one is refused, and only while a succession still names this connection.
     *
     * <p>
     * It takes the connection itself rather than an Organization and an id. The Organization is then the one on the row
     * the caller already resolved under its own scope, so a caller cannot turn this guard into a silent no-op by
     * passing an Organization the connection does not belong to.
     */
    void refuseIfPredecessorLosesADomain(SsoConnectionRecord connection, List<String> declaredDomains) {

        var successors = successorsOf(connection);
        if (successors.isEmpty()) {
            return;
        }
        var kept = normalised(declaredDomains);
        var lost = SsoConnectionService.emailDomainsOf(connection).stream().map(EmailDomainClaims::normalised)
                .filter(domain -> !kept.contains(domain)).toList();
        if (!lost.isEmpty()) {
            throw new ValidationException("SSO_SUCCESSION_PREDECESSOR_HOLDS_DOMAINS",
                    String.join(", ", lost) + " cannot be removed while the succession on "
                            + successors.getFirst().getDisplayName()
                            + " names this connection; closing that succession releases it");
        }
    }

    /**
     * Refuses to let a connection an open succession names as its predecessor be deleted.
     *
     * <p>
     * The migration's {@code ON DELETE RESTRICT} does refuse the row, but far too late to help:
     * {@link SsoConnectionService#delete} removes every one of the connection's Keycloak identity providers before it
     * ever reaches the database, so by the time the constraint fires, every {@code federated_identity} row on those
     * aliases is already gone. The database rolls back; Keycloak does not, and nothing records what was lost. This runs
     * before the broker is touched at all.
     */
    void refuseIfASuccessionNamesThisPredecessor(SsoConnectionRecord connection) {

        var successors = successorsOf(connection);
        if (!successors.isEmpty()) {
            throw new ValidationException("SSO_SUCCESSION_PREDECESSOR_IN_USE",
                    "this connection cannot be deleted while the succession on "
                            + successors.getFirst().getDisplayName()
                            + " names it; closing that succession releases it");
        }
    }

    /**
     * Which of a connection's Keycloak aliases may be destroyed: all of them, or none.
     *
     * <p>
     * The same question the two refusals above ask, answered rather than thrown, for the one caller that has no request
     * left to fail - {@code SsoConnectionService}'s best-effort cleanup of a save that may be about to fail. It answers
     * with a list rather than a boolean so that caller stays a single statement: an empty list is a documented no-op on
     * {@link IdentityBrokerAdmin#removeConnection}, and the decision, the reason and the record of it all stay here
     * rather than being spread across a branch there.
     *
     * <p>
     * Answering "none" leaves an identity provider standing that the rolled-back row no longer describes, and that is
     * the better half of the trade: the divergence is what the next save reconciles, while the deletion would take
     * every {@code federated_identity} row on the alias with it - the evidence the succession matches against, which
     * nothing can restore.
     *
     * <p>
     * It is asked <em>before</em> that save rather than after it fails, because the failure aborts the transaction and
     * this method reads. {@code SsoConnectionService.saveEnabledClaimingTenant} states that in full. The answer cannot
     * change in between, so the warning below is phrased as the standing state it is - the cleanup is withheld for as
     * long as the succession stands - rather than as a report of a failure that may never happen.
     *
     * <p>
     * Nothing to destroy short-circuits before the read, which is what keeps that warning off every successful save.
     * The caller asks about no aliases whenever the save it is protecting could not have failed that way in the first
     * place, and answering "all of them" for an empty list needs no database and no warning.
     */
    List<String> aliasesSafeToDestroy(SsoConnectionRecord connection, List<String> aliases) {

        if (aliases.isEmpty() || successorsOf(connection).isEmpty()) {
            return aliases;
        }
        log.warn("Broker cleanup is withheld for connection {} aliases {}: an open succession names it as its "
                + "predecessor, and destroying those identity providers would take the federated identities that "
                + "succession matches against", connection.getId(), aliases);
        return List.of();
    }

    /**
     * The Organization's connections declaring that they succeed this one. Closing nulls the column, so every row here
     * is a declaration still standing.
     */
    private List<SsoConnectionRecord> successorsOf(SsoConnectionRecord connection) {

        return repository.findByOrganizationIdAndSucceedsConnectionId(connection.getOrganizationId(),
                connection.getId());
    }

    /**
     * A connection may not succeed itself. {@link DeclaredSuccession#on} already answers with none for this, which
     * keeps such a declaration from ever reaching a provider, but failing closed there alone would silently ignore
     * something the customer stated and leave the console showing a window Keycloak never received.
     */
    private static void refuseSelfSuccession(SsoConnectionRecord connection, SsoConnectionRecord predecessor) {

        if (connection.getId().equals(predecessor.getId())) {
            throw new ValidationException("SSO_SUCCESSION_SELF",
                    "a connection cannot succeed itself: " + connection.getDisplayName());
        }
    }

    /** A succeeds B while B succeeds A. Not a security hole, but incoherent, and cheap to refuse where it is stated. */
    private static void refuseCycle(SsoConnectionRecord connection, SsoConnectionRecord predecessor) {

        if (connection.getId().equals(predecessor.getSucceedsConnectionId())) {
            throw new ValidationException("SSO_SUCCESSION_CYCLE", predecessor.getDisplayName() + " already succeeds "
                    + connection.getDisplayName() + ", so it cannot also be its predecessor");
        }
    }

    private void refuseWindowInThePast(Instant closesAt) {

        if (!closesAt.isAfter(Instant.now(clock))) {
            throw new ValidationException("SSO_SUCCESSION_WINDOW_PAST",
                    "a succession's end must be in the future: " + closesAt);
        }
    }

    /**
     * Every key must be a domain this connection routes and every value a domain the predecessor routes, both read from
     * {@code sso_connection_domain} rather than from what either connection has typed.
     *
     * <p>
     * The rows are what the rewrite is written onto and what the predecessor's aliases were derived from, so a key with
     * no row would be accepted and then silently dropped, and a value naming a domain the predecessor never served
     * would send the authenticator looking for an address that never existed.
     */
    private Map<String, String> validRewrites(SsoConnectionRecord connection, SsoConnectionRecord predecessor,
            Map<String, String> requested) {

        var ours = routedDomainsOf(connection.getId());
        var theirs = routedDomainsOf(predecessor.getId());
        var rewrites = new LinkedHashMap<String, String>();
        requested.forEach((domain, succeeded) -> {
            var from = EmailDomainClaims.normalised(domain);
            var to = EmailDomainClaims.normalised(succeeded);
            if (!ours.contains(from)) {
                throw new ValidationException("SSO_SUCCESSION_REWRITE_UNKNOWN_DOMAIN",
                        domain + " is not a domain this connection routes");
            }
            if (!theirs.contains(to)) {
                throw new ValidationException("SSO_SUCCESSION_REWRITE_UNKNOWN_DOMAIN",
                        succeeded + " is not a domain " + predecessor.getDisplayName() + " routes");
            }
            rewrites.put(from, to);
        });
        return rewrites;
    }

    /**
     * Writes each domain's rewrite onto its own row, and only where it changed.
     *
     * <p>
     * Written here rather than left to {@link ConnectionRouting#persist}, which inserts a row for a domain the
     * connection has just gained and never updates one it already holds - so the column would never be written at all
     * on the ordinary path, where every domain is already routing before anybody declares a succession.
     */
    private void writeRewrites(SsoConnectionRecord connection, Map<String, String> rewrites) {

        var changed = domainRepository.findBySsoConnectionId(connection.getId()).stream()
                .filter(row -> !Objects.equals(row.getSucceededDomain(),
                        rewrites.get(EmailDomainClaims.normalised(row.getDomain()))))
                .map(row -> row.toBuilder().succeededDomain(rewrites.get(EmailDomainClaims.normalised(row.getDomain())))
                        .build())
                .toList();
        domainRepository.saveAll(changed);
    }

    /**
     * Pushes the connection's current state to Keycloak without touching the credential, exactly as
     * {@link SsoConnectionService#updateDetails} does. The plan is recomputed from the same declared domains the
     * connection already carries, so this call retires nothing that a save made a moment earlier would not also have
     * retired: the only thing that has changed since is what {@link DeclaredSuccession} answers.
     *
     * <p>
     * <strong>The residual, stated because closing is not absolute.</strong> A reroute writes exactly the providers
     * {@code ProviderWrite.plannedFor} derives from the spec's routes, and routes are the connection's declared domains
     * intersected with the ones the Organization currently <em>proves</em>. So a domain that was routable when the
     * window was declared and whose DNS proof has since lapsed - or whose claim an operator has since revoked - has its
     * provider left out of this write and keeps all three {@code axonia.succeeds*} keys. There can be more than one.
     * {@code retiredAliases} does not catch them either: that list follows the customer's declaration, and a lapsed
     * domain is still declared.
     *
     * <p>
     * One provider escapes it, and only that one. A connection with <em>no</em> routable domain left has an empty route
     * set, and {@code ProviderWrite.plannedFor} answers an empty set with a single unrouted write of the <em>base
     * alias</em> - so that provider is rewritten and does lose the keys. It is a carve-out for one provider, not for
     * the connection: a connection whose two declared domains have both lapsed still leaves the second domain's derived
     * alias untouched, because that alias is neither a route to be written nor undeclared enough to be retired.
     *
     * <p>
     * So, exactly: the residual is <strong>every alias serving a domain that has stopped routing, less the base alias
     * in the one case where the connection has no routable domain left at all</strong>. The base alias is in it like
     * any other when its own domain has lapsed and another still routes.
     *
     * <p>
     * What that costs, precisely. Address matching goes on running on those aliases until {@code axonia.succeeds.until}
     * - the window's <em>original</em> end - passes, after which the authenticator fails closed on its own without any
     * write from here. It reaches nobody new: the clause requiring a federated identity on an alias of the predecessor
     * is enforced inside Keycloak and is untouched by this, so the accounts within reach are exactly the ones that
     * connection already authenticated. {@code verifyConnection} does not report it, because the check asserts over the
     * same route set.
     *
     * <p>
     * <strong>Proving the domain again is the only thing that clears it.</strong> That puts the domain back in the
     * route set, so the next write of any kind reaches its alias with a row that now declares no succession and takes
     * the keys off. Removing the domain from the connection does not: on a derived alias that retires the alias and
     * <em>deletes</em> the provider, which takes with it the very {@code federated_identity} rows this whole note is
     * about - an amputation, not a repair - and on the base alias, which is never retired, the keys simply stay until
     * the window's original end while any other domain still routes.
     *
     * <p>
     * It is not fixed here on purpose. Writing the lapsed alias as a routed provider would route a domain nobody
     * currently proves to it again, which is the squat the verified intersection exists to refuse; writing it as an
     * unrouted one cannot be said in a {@code BrokerRoute}, which requires a domain, so it would mean widening
     * {@code BrokerRerouteSpec} or changing what {@code KeycloakProviderReroute.apply} means for every other caller -
     * including making an ordinary display-name save strip live routing off a lapsed domain's provider, which no part
     * of this feature asked for.
     */
    private void reprovision(SsoConnectionRecord connection, String organizationId) {

        var alias = connection.getKeycloakIdpAlias();
        var plan = routing.planForUpdate(RoutePlanRequest.of(connection.getId(), organizationId, alias,
                SsoConnectionService.emailDomainsOf(connection)));
        var succession = DeclaredSuccession.on(connection, organizationId, repository);
        identityBrokerAdmin.rerouteConnection(BrokerRerouteSpec.builder().organizationId(organizationId)
                .protocol(connection.getProtocol()).provider(connection.getProvider()).baseAlias(alias)
                .routes(plan.routes()).retiredAliases(plan.retiredAliases())
                .organizationDomains(plan.organizationDomains()).provedByRecord(plan.provedByRecord())
                .ownedAliases(plan.ownedAliases()).displayName(connection.getDisplayName())
                .succeedsBaseAlias(succession.predecessorBaseAlias()).successionUntil(succession.until()).build());
    }

    private Map<String, String> rewritesOf(Long connectionId) {

        var rewrites = new LinkedHashMap<String, String>();
        for (var row : domainRepository.findBySsoConnectionId(connectionId)) {
            if (row.getSucceededDomain() != null) {
                // putIfAbsent rather than a collector with a merge function, for the reason ConnectionRouting states
                // about its own: two rows whose domains normalise to one value keep the first rather than throwing,
                // and a merge function nothing can reach is a line no test can cover.
                rewrites.putIfAbsent(EmailDomainClaims.normalised(row.getDomain()), row.getSucceededDomain());
            }
        }
        return rewrites;
    }

    private Set<String> routedDomainsOf(Long connectionId) {

        return domainRepository.findBySsoConnectionId(connectionId).stream().map(SsoConnectionDomainRecord::getDomain)
                .map(EmailDomainClaims::normalised).collect(Collectors.toSet());
    }

    private SsoConnectionRecord requireOwned(String organizationId, Long connectionId) {

        return repository.findByOrganizationIdAndId(organizationId, connectionId)
                .orElseThrow(() -> new NotFoundException("SSO connection not found: " + connectionId));
    }

    private static Set<String> normalised(List<String> domains) {

        return domains.stream().map(EmailDomainClaims::normalised).collect(Collectors.toSet());
    }
}
