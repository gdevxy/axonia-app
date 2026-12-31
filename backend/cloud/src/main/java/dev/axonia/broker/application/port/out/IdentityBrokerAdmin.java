package dev.axonia.broker.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.axonia.broker.domain.DomainSettlement;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;
import lombok.Builder;

/**
 * Outbound port for provisioning brokered identity providers in the organization's identity realm.
 *
 * <p>
 * The primary adapter is Keycloak's Admin REST API (Organizations model). An implementation must be idempotent across
 * repeated calls for the same route's {@code alias}.
 *
 * <p>
 * Error handling: adapter implementations let transport exceptions propagate unchecked; the calling service layer (a
 * later task) is responsible for mapping them to domain results.
 */
public interface IdentityBrokerAdmin {

    /**
     * Ensure the organization's Organization exists, then upsert each of {@code spec.routes()}'s brokered identity
     * providers, its attribute mappers, and its email-domain linkage, deleting the providers named by
     * {@code spec.retiredAliases()} last, only after a healthy verification verdict on the upserted routes. Deleting
     * them earlier would mean a failed verification leaves them destroyed while the database transaction rolls back to
     * still claiming those domains, orphaning real users' {@code federated_identity} rows irrecoverably.
     *
     * <p>
     * A spec whose {@code routes()} is empty still provisions exactly one identity provider, on
     * {@code spec.baseAlias()}, with no Organization domain routed to it. It is what proves the customer's credentials,
     * mapper set, SAML signature validation and entity ids are right: a call that provisioned nothing would report a
     * misconfigured connection healthy and defer the failure to whenever one of its domains is later verified. The same
     * write is also what unbinds an Organization domain still routed to the connection when its last domain loses
     * verification.
     *
     * <p>
     * The base alias is not always one of the routes, so that write is not always a re-write of something a route
     * covers. Alias assignment hands the base alias to whichever domain already holds it, or to the first domain of a
     * connection that has no route recorded at all - so a connection whose original domain was later dropped hands it
     * to nobody, and its base-alias provider survives as an unrouted provider carrying that domain's federated
     * identities.
     *
     * <p>
     * No upsert ever deletes it. {@code spec.baseAlias()} is never named in {@code retiredAliases}: it is the alias
     * {@code sso_connection.keycloak_idp_alias} still points at, every pre-existing member of the connection is
     * federated on it, and {@link #removeConnection} takes it out explicitly when the whole connection goes, so a write
     * path has no reason to. Retirement is for the aliases a connection's <em>other</em> domains were provisioned
     * under, and only once the customer has taken those domains off the connection.
     */
    void upsertConnection(BrokerConnectionSpec spec);

    /**
     * Re-point an existing connection's providers at a new set of routes, carrying no credential.
     *
     * <p>
     * The narrow sibling of {@link #upsertConnection}, and the only broker write a caller with no provider credential
     * may make. Declaring an email domain on a connection redirects sign-in and therefore has to reach Keycloak, but
     * the credential is write-only: it is never persisted here and never returned by the customer's console, so a
     * caller declaring a domain cannot supply one. This writes what it can know - which provider serves which domain,
     * and which domains the Organization carries - and leaves every provider's stored configuration exactly as it is.
     *
     * <p>
     * An alias that resolves to no provider is created, by copying the connection's own. Every provider of one
     * connection is the same customer identity provider serving a different domain, so the copy needs no credential
     * from the caller: the stored configuration carries it, exactly as it does on a re-point. What an implementation
     * must never do is compose a provider from nothing, which would carry no credential and fail every sign-in routed
     * to it while looking, from the row, exactly like a working route.
     *
     * <p>
     * Two cases have no usable source and must be refused whole. A connection with no provider under its base alias has
     * nothing to copy at all. A connection whose stored configuration carries a masked secret has something to copy
     * that would not work once copied: the broker answers a mask rather than the stored value and restores the real one
     * only when that mask is written back to the same provider, so the copy would store the mask itself as the
     * credential. The second case is every OIDC connection and no SAML one.
     *
     * <p>
     * An implementation must also preserve the stored configuration of each provider it writes. That is the whole
     * safety property of this operation: an implementation that replaced the configuration would take the customer's
     * client secret out of Keycloak on a rename.
     *
     * @param spec
     *            the routes to serve, the aliases to retire, the Organization's whole domain list, and the display name
     *            to show on the login page
     */
    void rerouteConnection(BrokerRerouteSpec spec);

    /**
     * What re-pointing an existing connection needs, and deliberately no {@code providerConfig} at all.
     *
     * <p>
     * Its absence is the type saying what {@link #rerouteConnection} promises: there is no field here through which a
     * caller could replace a credential, so no caller can, and no implementation has one to write.
     *
     * @param organizationId
     *            logical organization identifier
     * @param baseAlias
     *            the alias reserved at creation, never regenerated
     * @param routes
     *            the domain-to-alias routes this connection should serve after the write
     * @param retiredAliases
     *            aliases the customer has taken off the connection, to be deleted
     * @param organizationDomains
     *            every domain the Organization should carry once this write lands
     * @param provedByRecord
     *            the domains among them that a DNS record proves
     * @param ownedAliases
     *            the aliases the caller read back from its own rows. A provider carrying this connection's marker is
     *            its own as well
     * @param protocol
     *            with {@code provider}, which importers the connection's providers carry
     * @param provider
     *            the vendor, for the same reason
     * @param displayName
     *            human-readable name shown in the Keycloak login UI
     * @param succeedsBaseAlias
     *            the base alias of the connection this one succeeds, and null when nobody declared a succession for it
     * @param successionUntil
     *            when that window shuts, and null for the same reason. Carried here as well as on
     *            {@link BrokerConnectionSpec} because declaring or closing a succession is a credential-less write: the
     *            console holds no client secret, so it reaches Keycloak through {@link #rerouteConnection} alone. A
     *            caller that leaves both null is saying this connection is under no succession, and an implementation
     *            must take the keys off the provider rather than leave them - a display-name save that skipped them
     *            would leave a closed window running inside Keycloak
     */
    @Builder
    record BrokerRerouteSpec(String organizationId, String baseAlias, List<BrokerRoute> routes,
            List<String> retiredAliases, List<String> organizationDomains, Set<String> provedByRecord,
            List<String> ownedAliases, SsoProtocol protocol, IdpProvider provider, String displayName,
            String succeedsBaseAlias, Instant successionUntil) {

        public BrokerRerouteSpec {
            baseAlias = requireBaseAlias(baseAlias);
            routes = routes == null ? List.of() : routes;
            retiredAliases = retiredAliases == null ? List.of() : retiredAliases;
            organizationDomains = organizationDomains == null ? List.of() : organizationDomains;
            provedByRecord = provedByRecord == null ? Set.of() : provedByRecord;
            ownedAliases = ownedAliases == null ? List.of() : ownedAliases;
        }
    }

    /**
     * Remove the brokered IdPs identified by {@code aliases} from the organization's realm. No-ops for any alias
     * already absent, and for an empty list, which costs no admin-API call at all.
     */
    void removeConnection(String organizationId, List<String> aliases);

    /**
     * Brings the domains that are due in line with the Organization's claims and routes: one without a proof is given
     * up and free for another Organization, a proven one is bound to the provider that routes it or to none. A domain
     * that is not due stays as it is, and one the Organization never claimed is logged. A provider is removed only
     * where the settlement names it as left behind by a write that did not complete. An Organization Keycloak does not
     * know holds nothing, which is success.
     */
    void settle(String organizationId, DomainSettlement settlement);

    /**
     * Re-runs the post-provisioning checks for an existing connection without mutating it. Verification asserts the
     * configuration the connection is supposed to carry, not merely that the identity provider and its mappers exist:
     * every installed mapper's type must be supported by the provider, the realm user profile must declare every
     * attribute the mappers import, and (for SAML) the provider must be bound to its organization, be routing a real
     * email domain, validate signatures, and carry the correct entity ids and bindings.
     *
     * <p>
     * Asserting only presence is precisely what let a fully broken SAML connection ship under a green badge, so a new
     * provisioning key without a matching assertion here is a defect waiting to repeat that.
     *
     * <p>
     * A connection is only as healthy as the least healthy domain it claims, so every route is checked and the detail
     * names the domain that failed. Checking one and reporting on all of them is how a connection covering a fraction
     * of the people it claims came to report healthy, and this is the button an administrator presses right after a DNS
     * record propagates - which is exactly when a second domain becomes routable.
     *
     * <p>
     * Returns the first violation as the detail; never throws for an unhealthy result.
     */
    ConnectionCheck verifyConnection(ConnectionCheckSpec spec);

    /**
     * Everything verification needs to re-derive what a connection is supposed to look like. Verification asserts the
     * configuration, not merely the presence of the identity provider, so it needs the same inputs provisioning had:
     * the vendor decides which attribute mappers are intended, and the routes decide which providers must exist and
     * what organization routing each must carry.
     *
     * @param organizationId
     *            logical organization identifier, used to locate the Keycloak Organization
     * @param baseAlias
     *            the alias the connection reserved at creation, checked on its own when {@code routes} is empty -
     *            mirroring the provider provisioning writes for a connection with no routable domain
     * @param routes
     *            the domain-to-alias routes the connection is supposed to be serving, one provider each
     * @param protocol
     *            SSO protocol
     * @param provider
     *            IdP vendor, which selects the intended attribute mappers
     * @param samlTrustRoot
     *            what the row claims Keycloak validates SAML assertions against, and null when the row records no trust
     *            root: not a SAML connection, or written before the column existed. Either way there is nothing to
     *            cross-check against Keycloak.
     * @param samlMetadataUrl
     *            the federation-metadata address the row claims Keycloak downloads its validating certificates from,
     *            checked only when {@code samlTrustRoot} is {@code DESCRIPTOR_URL}. A row on that root and a Keycloak
     *            fetching from somewhere else agree on the flag and disagree on the only thing the flag is about, so
     *            the address is compared as well as the flag; null leaves it uncompared, for the same reason a null
     *            root does.
     * @param succeedsBaseAlias
     *            the base alias of the connection the row says this one succeeds, and null when the row declares no
     *            succession
     * @param successionUntil
     *            when the row says that window shuts, and null for the same reason. Both are what the provider's
     *            {@code axonia.succeeds*} keys are asserted against: a provider carrying a succession this pair does
     *            not declare is the relaxation outliving the decision that authorised it
     */
    @Builder
    record ConnectionCheckSpec(String organizationId, String baseAlias, List<BrokerRoute> routes, SsoProtocol protocol,
            IdpProvider provider, SamlTrustRoot samlTrustRoot, String samlMetadataUrl, String succeedsBaseAlias,
            Instant successionUntil) {

        public ConnectionCheckSpec {
            baseAlias = requireBaseAlias(baseAlias);
            routes = routes == null ? List.of() : routes;
        }
    }

    /** A spec without a base alias cannot be acted on: it is the provider a connection with no route falls back to. */
    private static String requireBaseAlias(String baseAlias) {
        if (baseAlias == null || baseAlias.isBlank()) {
            throw new IllegalArgumentException("a connection's base alias must not be null or blank");
        }
        return baseAlias;
    }

    /**
     * One email domain routed to the Keycloak identity provider alias serving it.
     *
     * <p>
     * Provisioning routes the Organization's {@code domain()} to {@code alias()} for every route it is given, on the
     * premise that a route always has a domain. The compact constructor makes that premise true by construction rather
     * than by caller discipline, and also catches the two arguments being swapped - both are plain strings, so nothing
     * else would.
     *
     * <p>
     * {@code succeededDomain} is which of the predecessor connection's domains this domain's addresses came from, and
     * null on every route whose addresses did not change - including every route of every connection under no
     * succession at all.
     */
    record BrokerRoute(String domain, String alias, String succeededDomain) {

        public BrokerRoute {
            if (domain == null || domain.isBlank()) {
                throw new IllegalArgumentException("a route's domain must not be null or blank");
            }
            if (alias == null || alias.isBlank()) {
                throw new IllegalArgumentException("a route's alias must not be null or blank");
            }
        }

        /**
         * A route nobody declared an address rewrite for, which is every route of every connection outside a
         * succession.
         *
         * <p>
         * Kept so that naming a domain and an alias stays the whole of what a route is at the great majority of the
         * places one is constructed. A rewrite is a fact about one customer's migration and is attached where that fact
         * is read - {@code ConnectionRouting.routesOf}, from the domain's own row - rather than passed as a null
         * through every caller that has no such fact to state.
         */
        public BrokerRoute(String domain, String alias) {
            this(domain, alias, null);
        }
    }

    /** Outcome of connection verification. {@code detail} is null when healthy. */
    record ConnectionCheck(boolean healthy, String detail) {

        public static ConnectionCheck ok() {
            return new ConnectionCheck(true, null);
        }

        public static ConnectionCheck unhealthy(String detail) {
            return new ConnectionCheck(false, detail);
        }
    }

    /**
     * All data needed to provision or refresh a brokered identity provider for one organization.
     *
     * @param organizationId
     *            logical organization identifier (used as the Keycloak Organization name)
     * @param baseAlias
     *            the alias this connection reserved when it was created, never regenerated afterwards because
     *            Keycloak's {@code federated_identity} rows hang off it. It is the alias a connection with no routable
     *            domain is provisioned under; a connection that has routes hands this same alias to whichever domain
     *            already holds it, so naming it here creates no second provider.
     * @param routes
     *            the domain-to-alias routes this connection provisions; each route's alias is upserted as a Keycloak
     *            identity provider bound to that route's own domain
     * @param retiredAliases
     *            aliases this connection provisioned in the past and no longer routes, to be deleted before anything is
     *            written. Supplied by the caller for the same reason {@code organizationDomains} is: the adapter sees
     *            one connection's current routes and nothing else, while a connection's past aliases live in the
     *            caller's own {@code sso_connection_domain} rows. Deriving them here instead - by matching aliases that
     *            look derived from {@code baseAlias} - would be a guess, and a wrong guess deletes a sibling
     *            connection's provider and orphans every federated identity on it: a connection displayed as
     *            {@code Okta Two Inc} takes the very alias {@code baseAlias} would derive for the domain
     *            {@code two.inc}. Omitting it deletes nothing, which is the harmless direction to be wrong in.
     * @param protocol
     *            SSO protocol
     * @param displayName
     *            human-readable name shown in the Keycloak login UI
     * @param organizationDomains
     *            every email domain the organization's Keycloak Organization should carry, used to reconcile the
     *            Organization's domain list. Empty leaves the Organization's current domains in place
     * @param provedByRecord
     *            the domains among them that a DNS record proves, which cover every connection of the Organization
     * @param provider
     *            IdP vendor; selects the attribute mappers provisioning intends, because vendors disagree on the claim
     *            names they emit by default
     * @param providerConfig
     *            protocol-specific config map merged into Keycloak's {@code config} field. The adapter adds the keys
     *            that only it can know: this deployment's SP entity id and the connection marker. Which email domains
     *            select the provider is not provider config since Keycloak 26.8; the adapter writes it onto the
     *            Organization.
     * @param ownedAliases
     *            exactly the aliases the caller read back from its own {@code sso_connection} /
     *            {@code sso_connection_domain} rows, and therefore the only ones an upsert may write over when a
     *            provider already exists under them. Keycloak's alias namespace is realm-global while axonia's
     *            uniqueness constraint is per Organization, so an alias that already exists in the realm is not by
     *            itself evidence that this caller owns it.
     *            <p>
     *            A list rather than a flag, because ownership is per alias. A caller asserting it owns the alias its
     *            connection was created under is asserting nothing at all about an alias derived for a domain the
     *            connection has never held: that one may name a sibling connection's provider, and writing it would
     *            repoint the sibling's members at this connection's identity provider while their
     *            {@code federated_identity} rows survived the swap.
     *            <p>
     *            Defaults to empty, the safe choice: an alias this caller did not just look up from its own row is
     *            refused rather than overwritten. A caller that under-reports gets {@code sso_alias_in_use} on a
     *            legitimate update, which is loud; one that over-reports silently overwrites, which is not.
     * @param succeedsBaseAlias
     *            the base alias of the connection this one succeeds, and null on every connection nobody declared a
     *            succession for, which is almost all of them. Read from the connection's own
     *            {@code succeeds_connection_id} and resolved to that predecessor's alias, never from anything a request
     *            carried: the Keycloak authenticator trusts this key and cannot tell whether the connection it names
     *            belongs to the same customer
     * @param successionUntil
     *            when that window shuts. The window travels in the provider configuration because the authenticator
     *            runs inside Keycloak and cannot reach this database, so a window that lapsed stops matching inside the
     *            flow itself with no write from here
     */
    @Builder
    record BrokerConnectionSpec(String organizationId, String baseAlias, List<BrokerRoute> routes,
            List<String> retiredAliases, SsoProtocol protocol, String displayName, List<String> organizationDomains,
            Set<String> provedByRecord, IdpProvider provider, Map<String, String> providerConfig,
            List<String> ownedAliases, String succeedsBaseAlias, Instant successionUntil) {

        public BrokerConnectionSpec {
            baseAlias = requireBaseAlias(baseAlias);
            routes = routes == null ? List.of() : routes;
            retiredAliases = retiredAliases == null ? List.of() : retiredAliases;
            organizationDomains = organizationDomains == null ? List.of() : organizationDomains;
            provedByRecord = provedByRecord == null ? Set.of() : provedByRecord;
            ownedAliases = ownedAliases == null ? List.of() : ownedAliases;
        }
    }
}
