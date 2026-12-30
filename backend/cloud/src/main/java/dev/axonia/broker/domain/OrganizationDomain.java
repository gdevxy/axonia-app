package dev.axonia.broker.domain;

import java.util.List;
import java.util.Map;

/**
 * One email domain of a Keycloak Organization, and the identity provider an address on it is sent to.
 *
 * <p>
 * Since Keycloak 26.8 email-domain routing lives on the Organization's domain rather than on the identity provider:
 * {@code identityProviderAlias} names the provider and {@code autoRedirect} is what sends a matching address there. The
 * two replace the {@code kc.org.domain} and {@code kc.org.broker.redirect.mode.email-matches} keys a provider used to
 * carry, which Keycloak 26.8's own migration moves here and deletes. Measured against a live 26.8.0: those keys are
 * still accepted and stored verbatim on a provider, and route nobody.
 *
 * <p>
 * Spelled as Keycloak's {@code OrganizationDomainRepresentation}, so it is written to the admin API and read back
 * unchanged.
 */
public record OrganizationDomain(String name, boolean verified, String identityProviderAlias, boolean autoRedirect) {

    public static OrganizationDomain unrouted(String name, boolean verified) {
        return new OrganizationDomain(name, verified, null, false);
    }

    public OrganizationDomain routedTo(String alias) {
        return new OrganizationDomain(name, verified, alias, true);
    }

    public boolean routesTo(String alias) {
        return alias.equals(identityProviderAlias) && autoRedirect;
    }

    /** Every domain on an organization representation, in the order Keycloak answered with them. */
    public static List<OrganizationDomain> of(Map<String, Object> organization) {
        if (!(organization.get("domains") instanceof List<?> list)) {
            return List.of();
        }
        return list.stream().filter(Map.class::isInstance).map(Map.class::cast).map(OrganizationDomain::parsed)
                .toList();
    }

    private static OrganizationDomain parsed(Map<?, ?> domain) {
        var alias = domain.get("identityProviderAlias") instanceof String held ? held : null;
        return new OrganizationDomain(String.valueOf(domain.get("name")), Boolean.TRUE.equals(domain.get("verified")),
                alias, Boolean.TRUE.equals(domain.get("autoRedirect")));
    }
}
