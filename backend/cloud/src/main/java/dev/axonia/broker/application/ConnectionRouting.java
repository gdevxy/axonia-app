package dev.axonia.broker.application;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.application.port.out.OrganizationRoutingLock;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.domain.ConnectionRoute;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.ProvedDomain;
import dev.axonia.broker.domain.SsoAliases;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.Builder;
import lombok.RequiredArgsConstructor;

/**
 * Everything a broker write needs to know about which domains a connection routes and under which aliases.
 *
 * <p>
 * Pulled out of {@code SsoConnectionService} rather than left as private methods there: the four lists a
 * {@code BrokerConnectionSpec} carries about routing - the routes themselves, the aliases being retired, the aliases
 * the connection owns, and the Organization's whole domain union - are one derivation over one table, and each of them
 * is wrong in a different, silent way if computed from a different premise. Keeping them in one class is what makes it
 * possible to state, once, which rows each is read from.
 *
 * <p>
 * Two premises run through all of it, and they are not the same premise. What the customer <em>declares</em> - the
 * domains typed on the connection - decides what exists: which routes are reserved, and which providers may be
 * destroyed. What is currently <em>verified</em> decides only what routes right now. A domain the customer still
 * declares but whose DNS proof has lapsed stops routing and keeps everything else; only a domain the customer took off
 * the connection is retired. Conflating the two is how a lapsed TXT record comes to delete an identity provider.
 *
 * <p>
 * {@code sso_connection_domain} is authoritative for routing; {@code sso_connection.keycloak_idp_alias} remains the
 * connection's base alias, reserved at creation and never regenerated because {@code federated_identity} rows hang off
 * it.
 *
 * <p>
 * Planning a write takes the Organization's {@link OrganizationRoutingLock}, which is why both plans demand the
 * caller's transaction rather than opening their own: a lock released when the plan returned would be released before
 * the Keycloak writes it exists to serialise.
 */
@Component
@RequiredArgsConstructor
public class ConnectionRouting {

    private final SsoConnectionDomainStore repository;
    private final EmailDomainClaims emailDomainClaims;
    private final OrganizationRoutingLock lock;
    private final EmailDomainRelease release;
    private final OrganizationRegistry organizations;

    /**
     * The routes the connection should be serving, and nothing else - what on-demand verification asserts against.
     *
     * <p>
     * Derived from exactly the inputs a write derives its routes from, so a health check can never assert a route set a
     * write would not have produced.
     */
    @Transactional(readOnly = true)
    public List<BrokerRoute> routesOf(RoutePlanRequest request) {

        return routesOf(request, repository.findBySsoConnectionId(request.connectionId()), provedDomainsOf(request));
    }

    /**
     * The plan for a connection that has just been inserted, and therefore owns no alias in the realm yet.
     *
     * <p>
     * {@code ownedAliases} is deliberately empty: the base alias was minted moments ago and belongs to no row of ours,
     * so an identity provider already answering to it is somebody else's and must be refused rather than overwritten.
     * What a create that did not complete left behind is never met here, because every alias is new, and
     * {@link EmailDomainRelease} removes it.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public ConnectionRoutePlan planForCreate(RoutePlanRequest request) {

        lock.lock(request.organizationId());
        return plan(request, List.of(), List.of());
    }

    /**
     * The plan for a connection that already exists, and therefore already owns aliases in the realm.
     *
     * <p>
     * {@code ownedAliases} is its base alias plus every alias its own {@code sso_connection_domain} rows carry, read
     * before this write replaces them - exactly the aliases this connection provisioned in the past, and nothing more.
     * Naming fewer would make the broker refuse a re-upsert of a second domain's provider with {@code sso_alias_in_use}
     * on an ordinary update. Naming more - the Organization's other connections' aliases, or an alias about to be
     * derived for a domain this connection has never held - would let one connection PUT over a sibling's identity
     * provider while the sibling's members kept their {@code federated_identity} rows, which is the whole failure that
     * check exists to prevent.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public ConnectionRoutePlan planForUpdate(RoutePlanRequest request) {

        lock.lock(request.organizationId());
        var existing = repository.findBySsoConnectionId(request.connectionId());
        return plan(request, existing, ownedAliases(request.baseAlias(), existing));
    }

    /**
     * The routes this connection is actually serving, each with its own last sign-in test - which is not the same
     * question as which of its domains are proved.
     *
     * <p>
     * Read from the rows a successful write left behind, intersected with what the Organization currently proves. Both
     * halves are load-bearing, and each one alone gets it wrong in a different direction. A row without the
     * intersection over-reports: {@link #persist} keeps a base-alias row while its domain is still declared even after
     * the proof lapses, and that reservation routes nobody. The proved set without the rows over-reports too: a proof
     * routes a domain at once only where the connection kept its row, and a domain without a row is proved and routes
     * nobody until the next save.
     *
     * <p>
     * One route per row: {@code uq_sso_connection_domain} makes the domain unique and {@link #persist} writes it
     * normalised, so no two rows of one connection can name the same domain.
     */
    @Transactional(readOnly = true)
    public List<ConnectionRoute> routesOf(SsoConnectionRecord connection) {

        var proved = namesCovering(connection.getId(),
                emailDomainClaims.provedDomainsOf(connection.getOrganizationId()));
        return repository.findBySsoConnectionId(connection.getId()).stream()
                .filter(row -> proved.contains(EmailDomainClaims.normalised(row.getDomain())))
                .map(row -> routeOf(connection, row)).toList();
    }

    /**
     * The base alias's proof is the connection's own test, never its row's: a test that passed before the first domain
     * existed still proves that domain's route, and {@code SsoConnectionDomainStore#stampRouteTestResult} is only ever
     * asked about a derived alias. A derived route's proof is its own row's.
     */
    private static ConnectionRoute routeOf(SsoConnectionRecord connection, SsoConnectionDomainRecord row) {

        var domain = EmailDomainClaims.normalised(row.getDomain());
        var alias = row.getKeycloakIdpAlias();
        if (alias.equals(connection.getKeycloakIdpAlias())) {
            return new ConnectionRoute(domain, alias, connection.getLastTestOutcome(),
                    ConnectionTestFailure.nameOf(connection.getLastTestDetail()), connection.getLastTestAt());
        }
        return new ConnectionRoute(domain, alias, ConnectionTestOutcome.storedOrNull(row.getLastTestOutcome()),
                row.getLastTestDetail(), row.getLastTestAt());
    }

    /** The aliases this connection's persisted routes carry, in row order and without repeats. */
    @Transactional(readOnly = true)
    public List<String> aliasesOf(Long connectionId) {

        return repository.findBySsoConnectionId(connectionId).stream()
                .map(SsoConnectionDomainRecord::getKeycloakIdpAlias).distinct().toList();
    }

    /**
     * Every realm-global Keycloak alias a connection's members can be federated on: the base alias it reserved at
     * creation, plus one per persisted route, base alias first and without repeats.
     *
     * <p>
     * <strong>Stated once because three callers decide different things from it, and they must not drift.</strong> It
     * is the set {@code SsoConnectionService.delete} asks {@code DuplicateAliasGuard} about and then destroys; it is
     * the set {@code SuccessionRecorder} reads clause 2's evidence out of; and it is the set
     * {@code SuccessionService.undo} clears when an administrator reverses a match. Let the second and third disagree
     * and undo silently misses the very alias the record was written against, leaving a member linked to somebody
     * else's account with nothing left to say so. {@link EntraTenantProof#connectionFor} says the same thing about its
     * own rule: two implementations would drift, and that is a security question rather than a style one.
     *
     * <p>
     * The base alias is not derivable and is not in {@code sso_connection_domain} for a connection with no routable
     * domain at all, which is why it is prepended rather than assumed to be among the rows.
     */
    @Transactional(readOnly = true)
    public List<String> everyAliasOf(SsoConnectionRecord connection) {

        return everyAliasOf(connection.getId(), connection.getKeycloakIdpAlias());
    }

    /** Every alias a deletion takes along: the ones it holds, and those of declared domains that lost their row. */
    @Transactional(readOnly = true)
    public List<String> aliasesToRemoveWith(SsoConnectionRecord connection) {

        var request = RoutePlanRequest.updating(connection, List.of());
        var existing = repository.findBySsoConnectionId(connection.getId());
        return Stream.concat(everyAliasOf(connection).stream(),
                aliasesWithoutARow(request, request.previousDomains(), existing)).distinct().toList();
    }

    /**
     * The same set, for the one caller that holds a connection's id and base alias rather than its row - the succession
     * recorder, whose predecessor arrives from {@code DeclaredSuccession} as exactly that pair.
     */
    @Transactional(readOnly = true)
    public List<String> everyAliasOf(Long connectionId, String baseAlias) {

        return Stream.concat(Stream.of(baseAlias), aliasesOf(connectionId).stream()).distinct().toList();
    }

    /**
     * Brings the connection's persisted rows in line with {@code routes}: a domain it has gained is inserted, and a
     * domain it no longer holds is deleted.
     *
     * <p>
     * "No longer holds" is not the same as "no longer routes". A row survives when its domain is routed, and it also
     * survives when it carries the base alias and its domain is still declared - even with the proof lapsed and the
     * route gone. That second case is the base alias's reservation, and it is the whole reason this method is not a
     * plain mirror of the route set. Every derived alias is a pure function of the domain
     * ({@link SsoAliases#forDomain}), so dropping a derived row costs nothing: the same domain re-verified later
     * derives the same alias and finds its own provider again. The base alias is not derivable from anything. Drop the
     * row that records which domain holds it and {@link ConnectionRoutes#assign} sees a connection with no routes at
     * all, hands the base alias to whichever domain verifies next, and the original domain - still declared, still
     * federated on that alias - comes back later on a brand new provider its members have never linked to.
     *
     * <p>
     * A domain the connection already routed is left untouched rather than re-saved, because
     * {@link ConnectionRoutes#assign} hands it back the very alias its row carries: there is nothing to update, and a
     * save would move {@code updated_at} on a row that did not change.
     */
    @Transactional
    public void persist(RoutePlanRequest request, List<BrokerRoute> routes) {

        var existing = repository.findBySsoConnectionId(request.connectionId());
        var routed = routes.stream().map(BrokerRoute::domain).collect(Collectors.toSet());
        var declared = declaredDomains(request);
        var held = existing.stream().map(SsoConnectionDomainRecord::getDomain).map(EmailDomainClaims::normalised)
                .collect(Collectors.toSet());

        repository
                .deleteAll(existing.stream().filter(row -> !kept(request.baseAlias(), routed, declared, row)).toList());
        repository.saveAll(routes.stream().filter(route -> !held.contains(route.domain()))
                .map(route -> row(request, route)).toList());
    }

    /**
     * Takes the Organization's {@link OrganizationRoutingLock} for a write that removes a connection rather than
     * planning one. Deleting a provider while a sibling's write is between reading the Organization's domains and
     * sending them back would have that write re-bind a domain to a provider that no longer exists.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockOrganization(String organizationId) {

        lock.lock(organizationId);
    }

    /** For a first write of a connection, so none is left behind by an Organization deleted in the meantime. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockForNewConnection(String organizationId) {

        lock.lock(organizationId);
        if (!organizations.organizationExists(organizationId)) {
            throw new NotFoundException("Organization not found");
        }
    }

    /**
     * Drops every route the connection holds, for a connection being deleted.
     *
     * <p>
     * Explicit rather than left to {@code sso_connection_domain}'s {@code ON DELETE CASCADE}: the cascade is a backstop
     * against a row surviving a delete issued anywhere else, not the application's way of expressing that these rows
     * belong to the connection.
     */
    @Transactional
    public void forget(Long connectionId) {

        repository.deleteBySsoConnectionId(connectionId);
    }

    private ConnectionRoutePlan plan(RoutePlanRequest request, List<SsoConnectionDomainRecord> existing,
            List<String> ownedAliases) {

        var proved = provedDomainsOf(request);
        var routes = routesOf(request, existing, proved);
        var written = routes.stream().map(BrokerRoute::alias).collect(Collectors.toSet());
        var provisioned = Stream.concat(Stream.of(request.baseAlias()), written.stream()).collect(Collectors.toSet());
        release.connectionWritten(request.organizationId(), provedDomainsTouched(request, existing, proved),
                createdAliases(request, existing, ownedAliases, provisioned), provisioned);
        return ConnectionRoutePlan.builder().routes(routes).retiredAliases(retiredAliases(request, existing, written))
                .ownedAliases(ownedAliases).organizationDomains(organizationDomains(request, routes, proved))
                .provedByRecord(proved.stream().filter(ProvedDomain::isProvedByRecord).map(ProvedDomain::name)
                        .collect(Collectors.toSet()))
                .build();
    }

    /**
     * The aliases this write may bring into being: neither one the connection holds, nor the one of a declared domain
     * whose claim was withdrawn, which still has the provider its members are linked to.
     */
    private static Set<String> createdAliases(RoutePlanRequest request, List<SsoConnectionDomainRecord> existing,
            List<String> ownedAliases, Set<String> provisioned) {

        var there = Stream
                .concat(ownedAliases.stream(), aliasesWithoutARow(request, request.previousDomains(), existing))
                .collect(Collectors.toSet());
        return provisioned.stream().filter(alias -> !there.contains(alias)).collect(Collectors.toSet());
    }

    private static List<String> provedDomainsTouched(RoutePlanRequest request, List<SsoConnectionDomainRecord> existing,
            List<ProvedDomain> proved) {

        var touched = Stream
                .of(request.typedDomains().stream(), request.previousDomains().stream(),
                        existing.stream().map(SsoConnectionDomainRecord::getDomain))
                .flatMap(Function.identity()).map(EmailDomainClaims::normalised).collect(Collectors.toSet());
        return proved.stream().map(ProvedDomain::name).filter(touched::contains).toList();
    }

    private List<BrokerRoute> routesOf(RoutePlanRequest request, List<SsoConnectionDomainRecord> existing,
            List<ProvedDomain> proved) {

        return withSucceededDomains(ConnectionRoutes.assign(ConnectionRoutes.ConnectionRoutesRequest.builder()
                .organizationId(request.organizationId()).baseAlias(request.baseAlias())
                .routableDomains(routableDomains(request, proved)).existing(existing).build()), existing);
    }

    /**
     * Attaches each route's address rewrite, read from the domain's own row.
     *
     * <p>
     * A post-step over alias assignment rather than part of it. Which alias serves which domain is a question about
     * this connection's history; which of a predecessor's domains a domain's addresses came from is a fact one customer
     * stated about one migration, and it is recorded per domain because a connection may carry a domain whose addresses
     * moved beside one whose addresses did not. A domain the connection has just gained carries no rewrite, which is
     * right: nobody has said what it succeeds.
     *
     * <p>
     * {@code putIfAbsent} rather than a collector with a merge function, so that two rows whose domains normalise to
     * one value keep the first rather than throwing. Not because that is reachable - {@link ConnectionRoutes#assign}
     * keys the same rows by the same normalised domain through {@code Collectors.toMap} with no merge at all, so such a
     * pair dies there first, one step earlier in this very method - but because a merge function nothing can reach is a
     * line no test can cover, and the collision-safe form costs nothing to write.
     */
    private static List<BrokerRoute> withSucceededDomains(List<BrokerRoute> routes,
            List<SsoConnectionDomainRecord> existing) {

        var succeeded = new LinkedHashMap<String, String>();
        for (var row : existing) {
            if (row.getSucceededDomain() != null) {
                succeeded.putIfAbsent(EmailDomainClaims.normalised(row.getDomain()), row.getSucceededDomain());
            }
        }
        return routes.stream()
                .map(route -> new BrokerRoute(route.domain(), route.alias(), succeeded.get(route.domain()))).toList();
    }

    /**
     * The aliases this connection provisioned in the past and the customer has since taken off it. The adapter deletes
     * exactly what is named here, so this list is the only thing standing between a routine save and an identity
     * provider - with every {@code federated_identity} row hanging off it - being destroyed irrecoverably.
     *
     * <p>
     * Retirement follows the declaration and never the verification. An alias is retired when its domain is gone from
     * the connection's typed domains, which is the customer saying that domain is no longer federated. It is
     * emphatically not retired because its domain stopped being routable: a TXT record that lapses, a claim an operator
     * revokes, a verified-domain race lost to another tenant - each of those makes the domain unroutable while the
     * customer is still declaring it, and each would otherwise delete a live provider on the connection's next save,
     * including a save that only changed the display name.
     *
     * <p>
     * The base alias is never retired here at all, whatever happened to its domain. It is the alias
     * {@code sso_connection.keycloak_idp_alias} still points at and the one every pre-existing member of the connection
     * is federated on, {@code SsoConnectionService.delete} already removes it explicitly when the whole connection
     * goes, and the port documents omission as the harmless direction to be wrong in. The reachable case that made this
     * non-negotiable: V86 backfills one row carrying the base alias, V81 backfills every claim unverified, so the first
     * administrator to prove their <em>second</em> domain and save would otherwise have handed the adapter their
     * original alias to delete.
     *
     * <p>
     * An alias this very write is also provisioning is excluded as well. Two rows may legitimately share one alias
     * while a domain is being moved between them, and deleting an alias that is simultaneously being written is
     * incoherent whichever order the adapter picks - it applies its own filter for the same reason, and naming it here
     * anyway would rely on that filter rather than on this list being right.
     */
    private static List<String> retiredAliases(RoutePlanRequest request, List<SsoConnectionDomainRecord> existing,
            Set<String> written) {

        var declared = declaredDomains(request);
        var given = request.previousDomains().stream()
                .filter(domain -> !declared.contains(EmailDomainClaims.normalised(domain))).toList();
        return Stream
                .concat(existing.stream()
                        .filter(row -> !declared.contains(EmailDomainClaims.normalised(row.getDomain())))
                        .map(SsoConnectionDomainRecord::getKeycloakIdpAlias),
                        aliasesWithoutARow(request, given, existing))
                .filter(alias -> !written.contains(alias) && !alias.equals(request.baseAlias())).distinct().toList();
    }

    /**
     * A claim that is withdrawn takes its route row along and leaves the provider, so the alias of a domain without a
     * row is derived again.
     */
    private static Stream<String> aliasesWithoutARow(RoutePlanRequest request, List<String> domains,
            List<SsoConnectionDomainRecord> existing) {

        var held = existing.stream().map(row -> EmailDomainClaims.normalised(row.getDomain()))
                .collect(Collectors.toSet());
        return domains.stream().map(EmailDomainClaims::normalised)
                .filter(domain -> !held.contains(domain) && EmailDomainClaims.isWellFormed(domain))
                .map(domain -> SsoAliases.forDomain(request.organizationId(), request.baseAlias(), domain));
    }

    /**
     * Every domain the Organization's Keycloak Organization should carry once this write lands: every route of every
     * other connection it has, plus this connection's new routes.
     *
     * <p>
     * The union is computed here rather than in {@code KeycloakOrganizations}, which writes exactly what it is given.
     * That is what lets a domain the customer removed actually leave: a reconciler that merged what it was told with
     * what Keycloak already held could only ever add. This connection's own rows are excluded before the merge for the
     * same reason - they are the state being replaced, not part of the answer.
     *
     * <p>
     * Another connection's rows are read back through the Organization's verified set, because a row is not by itself a
     * route. {@link #persist} keeps a base-alias row while its domain is declared even after the proof lapses, and a
     * row written when a domain was verified outlives a claim revoked afterwards - so taking every sibling row at face
     * value would route a domain nobody currently proves, which is the squat verification exists to refuse. A sibling's
     * row intersected with what the Organization has proved is exactly that sibling's routes.
     */
    private List<String> organizationDomains(RoutePlanRequest request, List<BrokerRoute> routes,
            List<ProvedDomain> proved) {

        var domains = repository.findByOrganizationId(request.organizationId()).stream()
                .filter(row -> !row.getSsoConnectionId().equals(request.connectionId()))
                .filter(row -> namesCovering(row.getSsoConnectionId(), proved)
                        .contains(EmailDomainClaims.normalised(row.getDomain())))
                .map(SsoConnectionDomainRecord::getDomain).map(EmailDomainClaims::normalised)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        routes.forEach(route -> domains.add(route.domain()));
        return domains.stream().toList();
    }

    private static List<String> ownedAliases(String baseAlias, List<SsoConnectionDomainRecord> existing) {

        return Stream
                .concat(Stream.of(baseAlias), existing.stream().map(SsoConnectionDomainRecord::getKeycloakIdpAlias))
                .distinct().toList();
    }

    /** Whether a persisted row survives this write. See {@link #persist} for why the base alias is special. */
    private static boolean kept(String baseAlias, Set<String> routed, Set<String> declared,
            SsoConnectionDomainRecord row) {

        var domain = EmailDomainClaims.normalised(row.getDomain());
        return routed.contains(domain) || (baseAlias.equals(row.getKeycloakIdpAlias()) && declared.contains(domain));
    }

    private List<ProvedDomain> provedDomainsOf(RoutePlanRequest request) {

        return emailDomainClaims.provedDomainsOf(request.organizationId());
    }

    private static Set<String> namesCovering(Long connectionId, List<ProvedDomain> proved) {

        return proved.stream().filter(domain -> domain.covers(connectionId)).map(ProvedDomain::name)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** What the administrator typed on the connection, in the form the claim table and the route rows compare in. */
    private static Set<String> declaredDomains(RoutePlanRequest request) {

        return request.typedDomains().stream().map(EmailDomainClaims::normalised).collect(Collectors.toSet());
    }

    /**
     * The subset of the declared domains whose proof covers this connection and that can safely become an alias, and
     * the only domains ever handed to Keycloak.
     *
     * <p>
     * Existing connections are not grandfathered: a row saved before verification existed keeps every domain it was
     * typed with, but from its next write onwards Keycloak is told only about the proved ones, and a claim that is
     * later revoked stops routing on that same next write. Grandfathering would have kept unproved domains routing.
     * What it costs is bounded, and bounded to routing alone: an empty result makes the connection's route set empty,
     * and the broker then writes the connection's base alias and unbinds every Organization domain an earlier write had
     * routed to the connection. Nothing here decides what is deleted - see {@link #retiredAliases}, which asks the
     * customer's declaration instead.
     *
     * <p>
     * This filter runs on a write. What Keycloak holds from an earlier one is settled with the claims by
     * {@link EmailDomainRelease}.
     *
     * <p>
     * Both sides are compared in their normalised form. The claim table stores a domain lower-cased, and a connection
     * may carry any casing, so an exact-string intersection would silently drop a domain whose owner had proved it.
     *
     * <p>
     * The shape filter is not redundant with that. {@link EmailDomainClaims#normalised} is explicitly documented as
     * making no judgement about whether a domain is well formed, and every routable domain is about to be turned into a
     * Keycloak alias by {@link SsoAliases#forDomain}, whose escaping is only injective over names that satisfy
     * {@link EmailDomainClaims#isWellFormed} - {@code ab-.cd.com} and {@code ab.-cd.com} derive one and the same alias.
     * A malformed domain is dropped from routing rather than refused, because it is read from the claim table rather
     * than from the request: refusing would make a connection uneditable over a row its administrator cannot see from
     * the connection form, and would make {@code verify} throw instead of reporting. Dropping costs that one domain its
     * routing, which is the same outcome an unverified domain already has.
     */
    private static List<String> routableDomains(RoutePlanRequest request, List<ProvedDomain> proved) {

        var declared = declaredDomains(request);
        return namesCovering(request.connectionId(), proved).stream().filter(declared::contains)
                .filter(EmailDomainClaims::isWellFormed).toList();
    }

    private static SsoConnectionDomainRecord row(RoutePlanRequest request, BrokerRoute route) {

        return SsoConnectionDomainRecord.builder().ssoConnectionId(request.connectionId())
                .organizationId(request.organizationId()).domain(route.domain()).keycloakIdpAlias(route.alias())
                .succeededDomain(route.succeededDomain()).build();
    }

    /**
     * What routing needs to know about one connection.
     *
     * @param connectionId
     *            the connection's own id, already assigned - a create plans after its DRAFT row is inserted, so this is
     *            never null and the Organization union can always exclude this connection's own rows
     * @param organizationId
     *            the owning Organization
     * @param baseAlias
     *            the alias reserved at creation, never regenerated
     * @param typedDomains
     *            what the administrator typed on the connection, proved or not. This is the customer's declaration, and
     *            the only thing allowed to decide that a provider may be destroyed
     * @param previousDomains
     *            what the connection declared until now, empty when nothing is being taken off it
     */
    @Builder
    public record RoutePlanRequest(Long connectionId, String organizationId, String baseAlias,
            List<String> typedDomains, List<String> previousDomains) {

        public RoutePlanRequest {
            previousDomains = previousDomains == null ? List.of() : previousDomains;
        }

        /** An update of {@code connection} that leaves it declaring {@code typedDomains}. */
        public static RoutePlanRequest updating(SsoConnectionRecord connection, List<String> typedDomains) {

            return RoutePlanRequest.builder().connectionId(connection.getId())
                    .organizationId(connection.getOrganizationId()).baseAlias(connection.getKeycloakIdpAlias())
                    .typedDomains(typedDomains).previousDomains(connection.getEmailDomains()).build();
        }

        /**
         * The four values in the order every caller has them, so a service composing one needs no helper of its own.
         */
        public static RoutePlanRequest of(Long connectionId, String organizationId, String baseAlias,
                List<String> typedDomains) {

            return RoutePlanRequest.builder().connectionId(connectionId).organizationId(organizationId)
                    .baseAlias(baseAlias).typedDomains(typedDomains).build();
        }
    }

    /**
     * The four routing lists a broker write carries, each read from a different premise.
     *
     * @param routes
     *            domain to alias, one identity provider each, over the domains that are declared and proved
     * @param retiredAliases
     *            aliases this connection provisioned in the past and the customer has taken off it, to be deleted.
     *            Never the base alias, and never merely unverified
     * @param ownedAliases
     *            the aliases this connection may write over when a provider already exists under them
     * @param organizationDomains
     *            every domain the Organization should carry, across all of its connections
     * @param provedByRecord
     *            the domains a DNS record proves, which cover every connection of the Organization
     */
    @Builder
    public record ConnectionRoutePlan(List<BrokerRoute> routes, List<String> retiredAliases, List<String> ownedAliases,
            List<String> organizationDomains, Set<String> provedByRecord) {
    }
}
