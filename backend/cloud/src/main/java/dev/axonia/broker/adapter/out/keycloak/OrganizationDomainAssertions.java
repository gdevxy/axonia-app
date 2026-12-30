package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheck;
import dev.axonia.broker.domain.OrganizationDomain;

/**
 * The rules a connection's Organization domains must satisfy, as pure functions over what Keycloak reported.
 *
 * <p>
 * A sibling of {@link BrokerConfigAssertions} rather than part of it: since Keycloak 26.8 which provider an email
 * domain selects is a fact about the Organization rather than about the provider, so these rules read a different
 * representation and are asserted from a different admin-API read.
 */
final class OrganizationDomainAssertions {

    /** The synthetic domain enterprise provisioning seeds an Organization with before a real one is known. */
    private static final String PLACEHOLDER_DOMAIN_SUFFIX = ".hub.invalid";

    private OrganizationDomainAssertions() {
    }

    /**
     * The Organization must carry the provider's email domain and route it to that provider, and must route no other
     * domain to it.
     *
     * <p>
     * A connection still routing on the provisioning placeholder can never match a real address, so that case is named
     * explicitly rather than folded into the generic missing-domain message: it points at a specific broken step.
     * Without the binding and the redirect an address matches the Organization but no provider is selected for it, and
     * the member is told their domain belongs to an organization they have no account in.
     */
    static ConnectionCheck organizationDomains(BrokerVerification v, List<OrganizationDomain> domains) {
        var expectedDomain = v.expectedDomain();
        if (expectedDomain == null) {
            return strayRoute(v, domains);
        }
        var organizationId = v.spec().organizationId();
        var held = domains.stream().filter(d -> d.name().equals(expectedDomain)).findFirst();
        if (held.isPresent()) {
            return held.get().routesTo(v.alias())
                    ? strayRoute(v, domains)
                    : ConnectionCheck.unhealthy("organization " + organizationId + " does not route " + expectedDomain
                            + " to identity provider " + v.alias() + " (routes it to " + routeOf(held.get()) + ")");
        }
        var placeholder = domains.stream().map(OrganizationDomain::name)
                .filter(d -> d.endsWith(PLACEHOLDER_DOMAIN_SUFFIX)).findFirst();
        if (placeholder.isPresent()) {
            return ConnectionCheck.unhealthy("organization " + organizationId
                    + " still carries the provisioning placeholder domain " + placeholder.get() + " instead of "
                    + expectedDomain + "; Keycloak cannot route by email domain");
        }
        return ConnectionCheck.unhealthy("organization " + organizationId + " does not carry email domain "
                + expectedDomain + " (has " + domains.stream().map(OrganizationDomain::name).toList() + ")");
    }

    /**
     * A provider must not still be selected for a domain it no longer serves, or it signs in people nobody routed to
     * it. Unbinding such a domain is a write provisioning makes, so it is asserted like the binding is.
     *
     * <p>
     * What the provider serves is every domain the connection routes to its alias, not only the one it was written for:
     * two routes whose aliases truncate to the same name become one provider that the Organization routes both domains
     * to.
     */
    private static ConnectionCheck strayRoute(BrokerVerification v, List<OrganizationDomain> domains) {
        var served = Stream
                .concat(Stream.ofNullable(v.expectedDomain()), v.spec().routes().stream()
                        .filter(route -> v.alias().equals(route.alias())).map(BrokerRoute::domain))
                .collect(Collectors.toSet());
        return domains.stream().filter(d -> v.alias().equals(d.identityProviderAlias()) && !served.contains(d.name()))
                .findFirst()
                .map(d -> ConnectionCheck.unhealthy("organization " + v.spec().organizationId() + " still routes "
                        + d.name() + " to identity provider " + v.alias() + ", which does not serve it"))
                .orElse(null);
    }

    private static String routeOf(OrganizationDomain domain) {
        if (domain.identityProviderAlias() == null) {
            return "no identity provider";
        }
        return domain.autoRedirect()
                ? domain.identityProviderAlias()
                : domain.identityProviderAlias() + " without redirecting to it";
    }
}
