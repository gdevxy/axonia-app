package dev.axonia.broker.adapter.out.keycloak;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.OrganizationRouting;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.BrokerVerificationException;
import dev.axonia.broker.domain.DomainSettlement;
import dev.axonia.broker.domain.SsoAliases;
import dev.axonia.broker.domain.SsoProtocol;

/**
 * Keycloak-backed {@link IdentityBrokerAdmin}.
 *
 * <p>
 * Drives the Keycloak Admin REST API (Keycloak 26, Organizations model) to provision and remove brokered identity
 * providers for organizations. Every call goes out as the {@code axonia-svc} service account, whose token the admin
 * client keeps and renews (ADR-0008).
 *
 * <p>
 * <strong>Admin-path only.</strong> This adapter must never be invoked on the authentication path; group membership for
 * access decisions is always resolved from the JWT {@code groups} claim.
 *
 * <p>
 * <strong>Reconciliation semantics for mappers:</strong> Keycloak treats a mapper's type as immutable, so mappers
 * cannot simply be PUT into place. Each upsert fetches the connection's current mappers and compares them against what
 * provisioning intends: a missing mapper is created, and a mapper whose type or config has drifted is deleted and
 * recreated. This is what heals a connection that was provisioned with a broken mapper type - the next upsert replaces
 * it rather than leaving it stuck. A 409 Conflict on mapper creation is tolerated as a benign race.
 *
 * <p>
 * Roadmap 0072's upgrade to 26.7.3 drove this class's identity-provider routes against the new image:
 * {@code SsoBrokerIntegrationTest} and {@code KeycloakSamlBrokerIntegrationTest} complete real brokered sign-ins
 * against a live Keycloak, and the full gate ran green in both suite orders. The specific representation quirk measured
 * below was not re-tested on its own, so it keeps the version it was measured on: renaming a measurement nobody re-ran
 * is a claim nobody checked.
 */
@Component
public class KeycloakIdentityBrokerAdapter implements IdentityBrokerAdmin {

    private static final Logger log = LoggerFactory.getLogger(KeycloakIdentityBrokerAdapter.class);

    /**
     * Names the connection a provider belongs to, so all of a connection's aliases can be recognised as one.
     *
     * <p>
     * Read inside the Keycloak process by {@code dev.axonia.keycloak.linking.SiblingAliases}, which is a separate
     * artifact compiled against Keycloak's SPI: the literal is duplicated rather than shared because this application
     * must not depend on the extension jar. {@code BrokerConfigAssertions} asserting it is what keeps the two ends
     * honest - a provider missing it, or carrying another connection's, reports unhealthy.
     *
     * <p>
     * Not derived from the alias. {@link SsoAliases}' derived-alias marker exists to prevent collisions, not to be
     * parsed, and re-deriving it across a process boundary would make a naming rule load-bearing for identity linking
     * where neither build could see it drift.
     */
    static final String CONNECTION_KEY = "axonia.connection";

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;
    private final KeycloakBrokerVerifier verifier;
    private final KeycloakOrganizations organizations;
    private final KeycloakBrokerMappers mappers;
    private final KeycloakProviderReroute reroute;

    KeycloakIdentityBrokerAdapter(@Qualifier("keycloakAdminRestClient") RestClient restClient,
            KeycloakGroupsProperties props) {
        this.restClient = restClient;
        this.props = props;
        this.verifier = new KeycloakBrokerVerifier(restClient, props);
        this.organizations = new KeycloakOrganizations(restClient, props);
        this.mappers = new KeycloakBrokerMappers(restClient, props);
        this.reroute = new KeycloakProviderReroute(restClient, props, this.organizations, this.mappers);
    }

    // -------------------------------------------------------------------------
    // Port implementation
    // -------------------------------------------------------------------------

    /**
     * The Organization's domains are routed after the provider writes, and the order is dictated by measured Keycloak
     * behaviour, not by taste: Keycloak 26.8 refuses to bind a domain to a provider that is not yet linked to the
     * Organization. See {@link KeycloakOrganizations#route}.
     *
     * <p>
     * Deleting the retired providers is the one destructive thing this method does, so it happens last, only after a
     * healthy verdict. Nothing forces it earlier: the routing write has already unbound every domain that pointed at a
     * provider this connection no longer routes, so a retired provider still standing routes nobody and is harmless.
     * Deleting it first would not be. Verification failing rolls the caller's transaction back to a database that still
     * claims those domains, while every {@code federated_identity} row on the deleted alias is gone for good - the
     * precise outcome {@link SsoAliases} exists to prevent, reached by a call that reported failure.
     *
     * <p>
     * The alias ownership check runs per alias about to be written, and before {@code organizations.ensure}: a refused
     * create must not leave behind a created or re-domained Keycloak Organization for the caller.
     */
    @Override
    public void upsertConnection(BrokerConnectionSpec spec) {
        var writes = ProviderWrite.plannedFor(spec.baseAlias(), spec.routes());
        var existedBefore = new LinkedHashMap<String, Boolean>();
        for (var write : writes) {
            existedBefore.put(write.alias(), writableAlias(spec, write.alias()));
        }

        var orgId = organizations.ensure(spec.organizationId(), spec.organizationDomains());

        var created = new CreatedProviders();
        try {
            for (var write : writes) {
                var exists = existedBefore.get(write.alias());
                created.write(write.alias(), exists, () -> writeProvider(spec, write, exists));
                mappers.reconcile(write.alias(), spec.protocol(), spec.provider());
                organizations.linkIdentityProvider(orgId, write.alias());
            }
            organizations.route(orgId, routingOf(spec, existedBefore.keySet()));
            requireHealthy(verifyRoutes(checkSpecOf(spec), false));
            writes.stream().filter(write -> !existedBefore.get(write.alias())).forEach(write -> put(spec, write));
            removeRetiredProviders(spec, existedBefore.keySet());
        } catch (RuntimeException failure) {
            compensateFailedCreate(spec, created.aliases(), failure);
            throw failure;
        }
    }

    /**
     * Every alias the connection holds, writes or is giving up is one whose domain bindings this write decides. Naming
     * fewer would leave a domain bound to a provider the connection no longer routes; naming a sibling connection's
     * alias would let this write unbind the sibling.
     */
    private static OrganizationRouting routingOf(BrokerConnectionSpec spec, Set<String> written) {
        var aliases = Stream.of(List.of(spec.baseAlias()), spec.ownedAliases(), spec.retiredAliases(), written)
                .flatMap(Collection::stream).collect(Collectors.toSet());
        return OrganizationRouting.of(spec.organizationDomains(), spec.provedByRecord(), spec.routes(), aliases);
    }

    private static void requireHealthy(ConnectionCheck check) {
        if (!check.healthy()) {
            throw new BrokerVerificationException(check.detail());
        }
    }

    /**
     * Re-points existing providers, carrying no credential and writing over no stored configuration.
     *
     * <p>
     * The work is {@link KeycloakProviderReroute}'s, and the two writes are deliberately not folded together: an upsert
     * composes a provider from a configuration its caller supplied, while this one reads a provider back and writes it
     * again with the configuration it already had. Only the deletion stays here, sharing the same rule the upsert path
     * follows - an alias this very call wrote is never deleted, however the caller labelled it.
     *
     * <p>
     * There is no verification pass and no compensation, unlike {@link #upsertConnection}. Nothing here creates a
     * provider, so there is nothing to orphan, and re-asserting a configuration this call did not write would report a
     * pre-existing misconfiguration against a rename.
     */
    @Override
    public void rerouteConnection(BrokerRerouteSpec spec) {
        var written = reroute.apply(spec);
        deleteAliases(spec.retiredAliases().stream().filter(alias -> !written.contains(alias)).toList());
    }

    /**
     * Whether {@code alias} already resolves to a provider in the realm, refusing the whole call when it does and the
     * caller has not named that alias as one of its own.
     *
     * <p>
     * Keycloak's alias namespace is realm-global and axonia's uniqueness constraint is per Organization, so an alias
     * that exists is not evidence that it is this caller's. PUTting over it would repoint another tenant's sign-in at
     * this caller's identity provider, and their existing federated_identity links would survive the swap.
     *
     * <p>
     * Ownership is asked per alias, never once for the spec. A connection owns the alias it was created under; an alias
     * derived for a domain it has never held is a name it has never touched, and {@link SsoAliases} keeping derived and
     * base aliases in disjoint namespaces is a second, independent guard on the same fact rather than a reason to drop
     * this one.
     */
    private boolean writableAlias(BrokerConnectionSpec spec, String alias) {
        var held = KeycloakIdentityProviders.find(restClient, props.realm(), alias);
        held.ifPresent(provider -> KeycloakIdentityProviders.requireOwned(provider, alias, spec.baseAlias(),
                spec.ownedAliases()));
        return held.isPresent();
    }

    /**
     * Deletes the providers of routes this connection no longer has, so a domain the customer removed stops resolving
     * to an identity provider rather than lingering as one nothing points at. Runs only after a healthy verdict - see
     * {@link #upsertConnection(BrokerConnectionSpec)} for why nothing forces it earlier.
     *
     * <p>
     * An alias this very call is about to write is never deleted, however the caller labelled it. Deleting and
     * recreating a live alias would orphan every {@code federated_identity} row hanging off it and sign those members
     * out for good, which is the one outcome {@link SsoAliases} exists to prevent.
     */
    private void removeRetiredProviders(BrokerConnectionSpec spec, Set<String> beingWritten) {
        deleteAliases(spec.retiredAliases().stream().filter(alias -> !beingWritten.contains(alias)).toList());
    }

    /**
     * Keycloak is not transactional with the caller's database transaction: a create that fails once a provider may
     * have been written - creating it, reconciling its mappers, linking it to the organization, in verification,
     * unhealthy or unable to complete, or deleting a retired provider - would otherwise leave behind an enabled
     * identity provider carrying the customer's email domains with no database row for an administrator to find or
     * delete. Home-domain routing could then send real users into a connection nobody owns.
     *
     * <p>
     * Only the aliases this call created are deleted, which is what preserves the deliberate policy that an update is
     * never rolled back: compensating one would delete a connection that pre-dated this call and was working, which is
     * worse than the orphan it would prevent. A fan-out that created some of its providers and updated others therefore
     * cleans up exactly the created ones. A create Keycloak refused with 409 is never deleted: another caller took the
     * alias after this call checked it, and the provider is theirs. Any other failure of the create is deleted, since a
     * 404 on that delete is success.
     *
     * <p>
     * Reuses {@link #removeConnection(String, List)} rather than a second deletion path. A cleanup failure is logged
     * and attached to the original failure as suppressed, never thrown in its place, so the detail an administrator
     * actually needs is always what propagates.
     */
    private void compensateFailedCreate(BrokerConnectionSpec spec, List<String> created, RuntimeException failure) {
        try {
            removeConnection(spec.organizationId(), created);
        } catch (RuntimeException cleanupFailure) {
            log.error("Failed to delete orphaned identity provider aliases={} after a failed create - "
                    + "manual cleanup required", created, cleanupFailure);
            failure.addSuppressed(cleanupFailure);
        }
    }

    @Override
    public ConnectionCheck verifyConnection(ConnectionCheckSpec spec) {
        return verifyRoutes(spec, true);
    }

    /**
     * What the connection being written is supposed to look like once written, for verification to assert.
     *
     * <p>
     * {@code samlTrustRoot} and {@code samlMetadataUrl} are both left unset: the upsert verifies the configuration it
     * is itself sending, and the row records that same root and that same address immediately afterwards, so there is
     * nothing yet for the two to have drifted apart on. The trust-root assertion is for {@link #verifyConnection},
     * which reads a row that may have drifted from Keycloak since it was last written.
     */
    private static ConnectionCheckSpec checkSpecOf(BrokerConnectionSpec spec) {
        return ConnectionCheckSpec.builder().organizationId(spec.organizationId()).baseAlias(spec.baseAlias())
                .routes(spec.routes()).protocol(spec.protocol()).provider(spec.provider())
                .succeedsBaseAlias(spec.succeedsBaseAlias()).successionUntil(spec.successionUntil()).build();
    }

    @Override
    public void removeConnection(String organizationId, List<String> aliases) {
        // organizationId is unused here - Keycloak IdP aliases are realm-unique; kept for port symmetry.
        if (aliases.isEmpty()) {
            // A caller with nothing to delete - an update whose verification failed, a connection that retired no
            // alias - makes no call at all.
            return;
        }
        deleteAliases(aliases);
    }

    @Override
    public void settle(String organizationId, DomainSettlement settlement) {
        organizations.settle(organizationId, settlement);
    }

    /**
     * 2xx = deleted, 404 = already absent, and both are success per the port contract - see {@link KeycloakDeletion}.
     */
    private void deleteAliases(List<String> aliases) {
        for (var alias : aliases) {
            KeycloakDeletion.whereAbsenceIsSuccess(restClient.delete()
                    .uri("/admin/realms/{realm}/identity-provider/instances/{alias}", props.realm(), alias),
                    "identity-provider/" + alias);
        }
    }

    // -------------------------------------------------------------------------
    // Identity provider
    // -------------------------------------------------------------------------

    /** A provider signs nobody in until it is complete, so a new one is created switched off and enabled last. */
    private void writeProvider(BrokerConnectionSpec spec, ProviderWrite write, boolean exists) {
        if (exists) {
            put(spec, write);
            return;
        }
        restClient.post().uri("/admin/realms/{realm}/identity-provider/instances", props.realm())
                .contentType(MediaType.APPLICATION_JSON).body(buildIdpBody(spec, write, false)).retrieve()
                .toBodilessEntity();
    }

    private void put(BrokerConnectionSpec spec, ProviderWrite write) {
        restClient.put().uri("/admin/realms/{realm}/identity-provider/instances/{alias}", props.realm(), write.alias())
                .contentType(MediaType.APPLICATION_JSON).body(buildIdpBody(spec, write, true)).retrieve()
                .toBodilessEntity();
    }

    /**
     * {@code hideOnLogin} is a top-level field on the representation, not a config key.
     *
     * <p>
     * Verified live against Keycloak 26.6: posting {@code config.hideOnLoginPage} is accepted with 201 and then
     * silently dropped from the stored representation, while top-level {@code hideOnLogin} round-trips. Using the
     * config key would therefore have looked like it worked and hidden nothing.
     *
     * <p>
     * Brokered connections are always hidden. The login page is shared by every tenant, so an unhidden per-tenant
     * button would advertise the existence of every customer to every visitor. Users reach their provider through
     * email-domain routing instead, which the Organization's domain enables - see {@link OrganizationDomain}.
     *
     * <p>
     * {@code trustEmail} is top-level too, and on because the address comes from the customer's own directory. Since
     * Keycloak 26.8.2 a member joining an Organization with domains through a provider that does not trust the address
     * is stopped to verify it by mail first, which an SSO member never expects. It decides nothing about linking:
     * {@code AliasLinkingProbeTest} measures siblings link the same either way, and that another connection asserting
     * an existing address is still stopped.
     */
    private Map<String, Object> buildIdpBody(BrokerConnectionSpec spec, ProviderWrite write, boolean enabled) {
        var providerId = spec.protocol() == SsoProtocol.OIDC ? "oidc" : "saml";
        return Map.of("alias", write.alias(), "providerId", providerId, "displayName", spec.displayName(), "enabled",
                enabled, "hideOnLogin", true, "trustEmail", true, "config", completeConfig(spec, write));
    }

    /**
     * Merges the caller's protocol config with the keys only this adapter can supply.
     *
     * <p>
     * {@code entityId} is <strong>our</strong> SAML entity id - the realm URL Keycloak puts in the Issuer of its
     * AuthnRequest - and it is deployment knowledge, so the domain never sets it. The IdP's own entity id travels as
     * {@code idpEntityId}. Feeding the customer's entity id into {@code entityId} made Keycloak introduce itself to
     * Entra using Entra's own identifier, which Entra rejects with {@code AADSTS700016}.
     *
     * <p>
     * No routing key is written here. Since Keycloak 26.8 which provider an email domain selects is a fact about the
     * Organization's domain, written by {@link KeycloakOrganizations#route}. {@code CONNECTION_KEY} is written
     * unconditionally, including for the unrouted base-alias provider, because that provider is the alias every
     * pre-existing member of the connection is federated on - the most important one to mark, not an edge case.
     *
     * <p>
     * {@link BrokerSuccessionKeys} answers with nothing at all for the connections nobody declared a succession for,
     * which is almost all of them. It has to be asked on every write even so: this path rebuilds the configuration from
     * the caller's map, so a declared window it skipped would be dropped by the next save carrying credentials. The
     * keys are cleared before they are written for the same reason the credential-less path clears them, and so that
     * both paths say the same thing rather than one of them resting on what its caller's map cannot contain.
     */
    private Map<String, String> completeConfig(BrokerConnectionSpec spec, ProviderWrite write) {
        var config = new LinkedHashMap<>(spec.providerConfig());
        if (spec.protocol() == SsoProtocol.SAML) {
            config.put("entityId", spEntityId());
        }
        config.put(CONNECTION_KEY, spec.baseAlias());
        BrokerSuccessionKeys.removeFrom(config);
        config.putAll(
                BrokerSuccessionKeys.of(spec.succeedsBaseAlias(), spec.successionUntil(), write.succeededDomain()));
        return config;
    }

    /** This realm's SAML Service Provider entity id. Package-private so verification asserts the same value. */
    String spEntityId() {
        return props.baseUrl() + "/realms/" + props.realm();
    }

    // -------------------------------------------------------------------------
    // Post-provisioning verification
    // -------------------------------------------------------------------------

    /**
     * The worst verdict across everything this connection provisions, with the failing domain named.
     *
     * <p>
     * A connection is only as healthy as the least healthy domain it claims. Verifying one domain and reporting on all
     * of them is the defect this exists to close: a connection covering a fraction of the people it says it covers used
     * to report healthy, and the administrator's only clue was a member who could not sign in.
     *
     * <p>
     * Each provider is checked on its own, so every assertion in {@link BrokerConfigAssertions} applies per route with
     * no notion of a route inside it. The first violation wins and the remaining routes are not read: the detail an
     * administrator acts on is one broken thing, and each further route costs several admin-API round trips.
     */
    private ConnectionCheck verifyRoutes(ConnectionCheckSpec spec, boolean inUse) {
        for (var write : ProviderWrite.plannedFor(spec.baseAlias(), spec.routes())) {
            var check = runVerification(spec, write, inUse);
            if (!check.healthy()) {
                return ConnectionCheck.unhealthy(detailNaming(write, check));
            }
        }
        return ConnectionCheck.ok();
    }

    /**
     * Which domain a violation belongs to is the whole diagnostic value of a multi-route verdict, so the domain leads
     * the detail. A connection routing no domain has none to name, and its detail already names the alias.
     */
    private static String detailNaming(ProviderWrite write, ConnectionCheck check) {
        return write.isRouted() ? write.domain() + ": " + check.detail() : check.detail();
    }

    /**
     * Keycloak returns 201 for a mapper type it does not know and silently discards writes to attributes the user
     * profile does not declare. Both failures shipped once; this method makes them impossible to ship quietly again.
     * The actual checks live in {@link KeycloakBrokerVerifier}, which is extracted out so this class's mapper
     * reconciliation and this verification stay independently readable and within the project's complexity gate.
     */
    private ConnectionCheck runVerification(ConnectionCheckSpec spec, ProviderWrite write, boolean inUse) {
        var installed = mappers.getMappers(write.alias());
        return verifier.verify(BrokerVerification.builder().spec(spec).write(write).installed(installed)
                .intended(KeycloakBrokerMappers.intendedMappers(spec.protocol(), spec.provider()))
                .expectedSpEntityId(spEntityId()).inUse(inUse).build());
    }

}
