package dev.axonia.broker.adapter.out.keycloak;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.ConnectionRoutes;
import dev.axonia.broker.application.OrganizationRouting;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRerouteSpec;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.shared.api.error.ValidationException;
import lombok.extern.slf4j.Slf4j;

/**
 * The credential-less half of {@link KeycloakIdentityBrokerAdapter}: re-pointing providers that already exist.
 *
 * <p>
 * Its own class rather than four more methods on the adapter, because the two writes are opposites and reading them
 * side by side is what keeps them apart. An upsert composes a provider from a configuration its caller supplied; this
 * reads a provider back and writes it again with the configuration it already had, which is the only way a caller with
 * no credential can change which domain a provider serves without destroying the credential in the process.
 *
 * <p>
 * Stateless and instantiated directly, like every other collaborator the adapter holds.
 */
@Slf4j
class KeycloakProviderReroute {

    /**
     * What an administrator is told when the connection has no provider to copy from.
     *
     * <p>
     * This used to be the answer to declaring a second domain, on the reasoning that a second provider needs the
     * credential this write does not carry. That reasoning was wrong about where the credential lives: Keycloak holds
     * it, {@link #configOf} already carries it across on every re-point, and a connection's providers differ only in
     * their alias and the domain routed to them. So a second domain is now served by copying the connection's own
     * provider rather than refused, and what remains here is the case that genuinely cannot be served - a connection
     * with no provider anywhere to copy.
     *
     * <p>
     * It says nothing about aliases. An alias is an internal name a customer has never seen and cannot act on, and the
     * only act available to them is supplying the credential a full save carries.
     */
    static final String NOTHING_TO_COPY = "This connection has no identity provider yet, so its domains cannot be routed from here. "
            + "Save the connection with its credentials first.";

    /**
     * What an administrator is told when the connection's own provider cannot be copied.
     *
     * <p>
     * Keycloak answers {@code **********} rather than the stored value for every secret its admin API holds, and
     * restores the real one only when that mask is written back to <em>the same</em> provider. A create has no stored
     * value to restore, so a copy carrying the mask would store the mask itself as the credential, and every sign-in
     * routed to the new provider would fail the back-channel token call with {@code invalid_client_credentials} while
     * the console reported a healthy route. That is measured, not deduced: {@code AliasLinkingProbeTest.createAlias}
     * hit exactly this and had to substitute the real secret from the committed realm.
     *
     * <p>
     * So the credential really is needed here, and only here. A SAML connection carries no masked key at all and is
     * copied without one; an OIDC connection cannot be.
     *
     * <p>
     * The wording promises no console flow, because there is none: {@code SsoConnectionService.update} takes both a
     * credential and a domain list and would provision the second registration, but every console step reaching it
     * carries the stored domains forward unchanged ({@code connection-update.ts}), so re-saving credentials adds no
     * domain. Routing a second domain on an OIDC connection is reachable through the API alone today.
     */
    static final String NEEDS_CREDENTIALS = "Routing another domain on this connection sets up a second registration, and the stored "
            + "credential cannot be read back to copy into it. Only a save carrying the connection's credentials can create one.";

    /** Keycloak's {@code ComponentRepresentation.SECRET_VALUE}: what the admin API answers instead of a secret. */
    private static final String SECRET_MASK = "**********";

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;
    private final KeycloakOrganizations organizations;
    private final KeycloakBrokerMappers mappers;

    KeycloakProviderReroute(RestClient restClient, KeycloakGroupsProperties props, KeycloakOrganizations organizations,
            KeycloakBrokerMappers mappers) {
        this.restClient = restClient;
        this.props = props;
        this.organizations = organizations;
        this.mappers = mappers;
    }

    /**
     * Writes every provider the spec's routes name - re-pointing the ones that exist, creating the ones a newly
     * declared domain needs - and answers with the aliases it wrote.
     *
     * <p>
     * Every provider is read, and every ownership question settled, before anything is written, so a route this
     * operation cannot serve refuses the whole call rather than leaving half of a connection re-pointed. The caller
     * deletes the retired aliases afterwards, using the answer to keep an alias this call just wrote from being deleted
     * by the same breath.
     *
     * <p>
     * A connection that has never been brokered is not a refusal, it is nothing to do. A SAML connection saved without
     * its metadata is exactly that: {@code SsoConnectionService.create} returns before calling the broker, on purpose,
     * because there is no identity provider to describe yet. Renaming one has to work - the console offers that state
     * as the ordinary way to start a SAML connection - and there is no provider whose display name could differ from
     * the row's. It is recognised by carrying no route at all AND having no provider under its base alias.
     */
    List<String> apply(BrokerRerouteSpec spec) {

        var writes = ProviderWrite.plannedFor(spec.baseAlias(), spec.routes());
        var live = new LinkedHashMap<String, Map<String, Object>>();
        for (var write : writes) {
            live.put(write.alias(), owned(spec, write.alias(), read(write.alias())));
        }
        if (spec.routes().isEmpty() && live.get(spec.baseAlias()) == null) {
            return List.of();
        }

        var source = copySource(spec, live);
        var orgId = organizations.ensure(spec.organizationId(), spec.organizationDomains());
        var created = new ArrayList<String>();
        try {
            for (var write : writes) {
                var provider = live.get(write.alias());
                if (provider == null) {
                    // Recorded between the two writes, never before them. A POST that failed brought nothing
                    // into being, and the way it fails is 409 - the alias was taken between this call's read
                    // and its write - so an alias recorded before the POST would have discard delete the
                    // provider that beat us to it, along with every federated identity hanging off it.
                    create(spec, write, source);
                    created.add(write.alias());
                } else {
                    put(spec, write, provider);
                }
                mappers.reconcile(write.alias(), spec.protocol(), spec.provider());
            }
            for (var alias : live.keySet()) {
                organizations.linkIdentityProvider(orgId, alias);
            }
            organizations.route(orgId, routingOf(spec, live.keySet()));
            writes.stream().filter(write -> created.contains(write.alias()))
                    .forEach(write -> put(spec, write, asCopy(source, write.alias())));
        } catch (RuntimeException failure) {
            discard(created);
            throw failure;
        }
        return List.copyOf(live.keySet());
    }

    /**
     * The provider a route names, having established that this caller may write it.
     *
     * <p>
     * Absence is not a refusal here, which is the whole change: an alias resolving to nothing is a name nobody holds,
     * and {@link #create} brings it into being from the connection's own provider. An alias resolving to a provider
     * this caller has not named as its own is somebody else's, and PUTting over it would repoint another tenant's
     * sign-in while their {@code federated_identity} rows survived the swap.
     *
     * <p>
     * That is deliberately the same rule {@code KeycloakIdentityBrokerAdapter.writableAlias} applies on an upsert:
     * ownership is asked only of an alias that exists. The two paths disagreeing about when an alias may be created is
     * exactly how the console came to refuse a second domain that a full save would have provisioned.
     */
    private static Map<String, Object> owned(BrokerRerouteSpec spec, String alias, Map<String, Object> provider) {

        if (provider != null) {
            KeycloakIdentityProviders.requireOwned(provider, alias, spec.baseAlias(), spec.ownedAliases());
        }
        return provider;
    }

    /**
     * The provider a missing alias is copied from, or null when nothing is missing.
     *
     * <p>
     * Always the connection's base alias, never a sibling: it is the one alias {@link ConnectionRoutes} guarantees the
     * connection has held since it was created, and the one no update ever retires. It is usually already in hand from
     * the read loop above, and read separately only for a connection whose base alias currently carries no route -
     * which happens when the domain that held it was withdrawn while others remained.
     *
     * <p>
     * Two things make a source unusable, and they are different failures. A connection with no provider under its base
     * alias has nothing to copy at all. A connection whose provider carries a masked secret has something to copy that
     * would not work once copied, which is worse than refusing, because the route would look healthy and sign nobody
     * in. The mask is looked for by value rather than by key, so whatever Keycloak decides to mask stays covered.
     */
    private Map<String, Object> copySource(BrokerRerouteSpec spec, Map<String, Map<String, Object>> live) {

        if (!live.containsValue(null)) {
            return null;
        }
        var base = live.containsKey(spec.baseAlias()) ? live.get(spec.baseAlias()) : read(spec.baseAlias());
        if (base == null) {
            throw new ValidationException("SSO_ROUTE_NOTHING_TO_COPY", NOTHING_TO_COPY);
        }
        if (configOf(base).containsValue(SECRET_MASK)) {
            throw new ValidationException("SSO_ROUTE_NEEDS_CREDENTIALS", NEEDS_CREDENTIALS);
        }
        return base;
    }

    /**
     * Brings a newly declared domain's provider into being by copying the connection's own.
     *
     * <p>
     * Every provider of one connection is the same customer identity provider serving a different domain, so the
     * credential this write does not carry is not needed: Keycloak already holds it, on the alias being copied, and
     * {@link #configOf} carries it across exactly as it does on a re-point.
     *
     * <p>
     * {@code internalId} is dropped because Keycloak assigns it, and the alias is overwritten because the copy still
     * names the alias it came from. The caller writes the importers next, and enables the provider once its domain is
     * routed.
     */
    private void create(BrokerRerouteSpec spec, ProviderWrite write, Map<String, Object> source) {

        var body = rewritten(asCopy(source, write.alias()), spec, write);
        body.put("enabled", false);
        restClient.post().uri("/admin/realms/{realm}/identity-provider/instances", props.realm())
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
    }

    private static Map<String, Object> asCopy(Map<String, Object> source, String alias) {
        var copy = new LinkedHashMap<>(source);
        copy.put("alias", alias);
        copy.put("enabled", true);
        copy.remove("internalId");
        return copy;
    }

    /**
     * Deletes the providers this call created, after something later in the same call failed.
     *
     * <p>
     * Only ever an alias that resolved to nothing when this call started, so it can destroy no
     * {@code federated_identity} row anybody holds. Without it a failed write leaves a provider standing under an alias
     * the caller's rolled-back transaction no longer records as its own, and the next attempt at the same domain is
     * refused with {@code sso_alias_in_use} forever.
     *
     * <p>
     * A failure to clean up is logged rather than thrown, because the exception that brought us here is the one the
     * administrator needs to read.
     */
    private void discard(List<String> created) {

        for (var alias : created) {
            try {
                restClient.delete()
                        .uri("/admin/realms/{realm}/identity-provider/instances/{alias}", props.realm(), alias)
                        .retrieve().toBodilessEntity();
            } catch (RuntimeException cleanupFailure) {
                log.error("Failed to delete identity provider alias={} created by a reroute that then failed - "
                        + "manual cleanup required", alias, cleanupFailure);
            }
        }
    }

    /**
     * Null rather than an exception for an absent provider, so the caller decides what absence means. Only a 404 is
     * absence; see {@link KeycloakIdentityProviders} for why any other failure is thrown.
     */
    private Map<String, Object> read(String alias) {

        return KeycloakIdentityProviders.find(restClient, props.realm(), alias).orElse(null);
    }

    /**
     * The stored representation with the connection's keys and the display name replaced, and nothing else.
     *
     * <p>
     * The configuration map is carried across rather than rebuilt. Every credential Keycloak holds for this provider is
     * in it and this call has none of them to supply, so rebuilding would blank the customer's client secret on a
     * rename. Which domain the provider serves is not written here: it is the Organization's to say, and
     * {@link KeycloakOrganizations#route} says it once every provider is in place.
     */
    private void put(BrokerRerouteSpec spec, ProviderWrite write, Map<String, Object> provider) {

        restClient.put().uri("/admin/realms/{realm}/identity-provider/instances/{alias}", props.realm(), write.alias())
                .contentType(MediaType.APPLICATION_JSON).body(rewritten(provider, spec, write)).retrieve()
                .toBodilessEntity();
    }

    /** The stored representation with the connection's keys and the display name replaced, and nothing else. */
    private static LinkedHashMap<String, Object> rewritten(Map<String, Object> provider, BrokerRerouteSpec spec,
            ProviderWrite write) {

        var body = new LinkedHashMap<>(provider);
        body.put("config", connectionConfig(configOf(provider), spec, write));
        body.put("displayName", spec.displayName());
        return body;
    }

    /**
     * The succession keys are taken off before they are written back, for a sharp reason. A connection that has closed
     * its window declares no succession here, and a write that merely skipped the keys would leave the relaxation
     * running inside Keycloak after the customer ended the decision that authorised it. That is also why every caller
     * of {@code rerouteConnection} passes the connection's current succession state and not only the one that declares
     * a new window: an ordinary display-name save that passed nothing would otherwise strip a live succession off the
     * provider.
     */
    private static Map<String, Object> connectionConfig(Map<String, Object> config, BrokerRerouteSpec spec,
            ProviderWrite write) {

        BrokerSuccessionKeys.removeFrom(config);
        config.put(KeycloakIdentityBrokerAdapter.CONNECTION_KEY, spec.baseAlias());
        config.putAll(
                BrokerSuccessionKeys.of(spec.succeedsBaseAlias(), spec.successionUntil(), write.succeededDomain()));
        return config;
    }

    /**
     * Every alias the connection holds, writes or is giving up is one whose domain bindings this write decides - see
     * {@link OrganizationRouting}.
     */
    private static OrganizationRouting routingOf(BrokerRerouteSpec spec, Set<String> written) {

        var aliases = Stream.of(List.of(spec.baseAlias()), spec.ownedAliases(), spec.retiredAliases(), written)
                .flatMap(Collection::stream).collect(Collectors.toSet());
        return OrganizationRouting.of(spec.organizationDomains(), spec.provedByRecord(), spec.routes(), aliases);
    }

    /** Copied key by key rather than cast: the representation is untyped JSON, and a cast here is a lie about it. */
    private static Map<String, Object> configOf(Map<String, Object> provider) {

        var config = new LinkedHashMap<String, Object>();
        if (provider.get("config") instanceof Map<?, ?> stored) {
            stored.forEach((key, value) -> config.put(String.valueOf(key), value));
        }
        return config;
    }
}
