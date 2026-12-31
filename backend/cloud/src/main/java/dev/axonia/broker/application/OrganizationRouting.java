package dev.axonia.broker.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.domain.OrganizationDomain;

/**
 * What one connection's write says about its Organization's email domains.
 *
 * <p>
 * An Organization's domain list is shared by every connection it has, and since Keycloak 26.8 each domain also names
 * the identity provider it routes to. One connection's write may therefore decide only its own part of that list: the
 * domains it routes are bound to its own providers, and a domain bound to one of its providers that it no longer routes
 * is unbound. Every other domain keeps exactly the binding Keycloak holds, as it did when a sibling connection's
 * binding lived on the sibling's own provider and this write never touched it.
 *
 * @param domains
 *            every domain the Organization should carry once this write lands, across all of its connections. Empty
 *            leaves the Organization's current domains in place: the reconciler never blanks a domain list that other
 *            connections may be routing by
 * @param provedByRecord
 *            the domains among them that a DNS record proves, which Keycloak keeps as verified
 * @param aliasByDomain
 *            this connection's routes, domain to the alias that serves it
 * @param connectionAliases
 *            every alias this connection holds, writes or is giving up - the bindings it may clear
 */
public record OrganizationRouting(List<String> domains, Set<String> provedByRecord, Map<String, String> aliasByDomain,
        Set<String> connectionAliases) {

    public static OrganizationRouting of(List<String> domains, Set<String> provedByRecord, List<BrokerRoute> routes,
            Set<String> connectionAliases) {
        var aliasByDomain = new LinkedHashMap<String, String>();
        routes.forEach(route -> aliasByDomain.putIfAbsent(route.domain(), route.alias()));
        return new OrganizationRouting(domains, provedByRecord, aliasByDomain, connectionAliases);
    }

    /** The domains the Organization should carry, given the ones it carries now. */
    public List<OrganizationDomain> applyTo(List<OrganizationDomain> held) {
        var byName = held.stream().collect(Collectors.toMap(OrganizationDomain::name, Function.identity(),
                (first, second) -> first, LinkedHashMap::new));
        var names = domains.isEmpty() ? List.copyOf(byName.keySet()) : domains;
        return names.stream().map(name -> desired(name, byName.get(name))).toList();
    }

    private OrganizationDomain desired(String name, OrganizationDomain held) {
        var verified = provedByRecord.contains(name);
        var alias = aliasByDomain.get(name);
        if (alias != null) {
            return OrganizationDomain.unrouted(name, verified).routedTo(alias);
        }
        if (held != null && held.identityProviderAlias() != null
                && !connectionAliases.contains(held.identityProviderAlias())) {
            return held.verifiedAs(verified);
        }
        return OrganizationDomain.unrouted(name, verified);
    }
}
