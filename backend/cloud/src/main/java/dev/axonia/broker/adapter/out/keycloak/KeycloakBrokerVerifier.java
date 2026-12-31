package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheck;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.OrganizationDomain;

/**
 * Reads a connection's actual state out of Keycloak and runs {@link BrokerConfigAssertions} over it.
 *
 * <p>
 * Verification asserts the configuration the connection is supposed to carry, not merely that the identity provider and
 * its mappers exist. That distinction is the whole point: a presence check cannot see a missing organization binding, a
 * domain routed to the wrong provider, a placeholder email domain, disabled signature validation or a swapped entity
 * id, which is how eight separate SAML defects shipped under a green "Verified" badge.
 *
 * <p>
 * Checks run cheapest and most fundamental first, and the first violation wins: a connection with no mappers should say
 * so rather than complain about a binding. Each stage issues only the admin-API reads it needs, so an early violation
 * costs no further round trips; the provider and its Organization are the one pair read together.
 */
class KeycloakBrokerVerifier {

    private final RestClient restClient;
    private final KeycloakGroupsProperties props;

    KeycloakBrokerVerifier(RestClient restClient, KeycloakGroupsProperties props) {
        this.restClient = restClient;
        this.props = props;
    }

    ConnectionCheck verify(BrokerVerification v) {
        return BrokerConfigAssertions
                .firstViolation(List.of(() -> BrokerConfigAssertions.mappersPresent(v), () -> mappersHealthy(v),
                        () -> BrokerConfigAssertions.mappersCurrent(v), () -> providerAndOrganization(v)));
    }

    private ConnectionCheck mappersHealthy(BrokerVerification v) {
        return BrokerConfigAssertions.mappersHealthy(v, getSupportedMapperTypes(v.alias()),
                getDeclaredProfileAttributes());
    }

    /**
     * Reading the provider back rather than trusting the write is the point: Keycloak accepts and silently discards
     * config keys it does not recognise, so a key can be posted successfully and simply not be there afterwards.
     *
     * <p>
     * The provider and its Organization are read together because neither half can be judged alone: the provider's link
     * must name this Organization, and the Organization's domains must name this provider.
     */
    private ConnectionCheck providerAndOrganization(BrokerVerification v) {
        var idp = getIdentityProvider(v.alias());
        if (idp == null) {
            return ConnectionCheck.unhealthy("identity provider " + v.alias() + " is not present in the realm");
        }
        var organization = getOrganization(v.spec().organizationId());
        if (organization == null) {
            return ConnectionCheck
                    .unhealthy("organization " + v.spec().organizationId() + " is not present in the realm");
        }
        return BrokerConfigAssertions.firstViolation(List.of(
                () -> BrokerConfigAssertions.providerConfig(v, idp, (String) organization.get("id")),
                () -> OrganizationDomainAssertions.organizationDomains(v, OrganizationDomain.of(organization))));
    }

    // -------------------------------------------------------------------------
    // Keycloak reads
    // -------------------------------------------------------------------------

    private Map<String, Object> getIdentityProvider(String alias) {
        return KeycloakIdentityProviders.find(restClient, props.realm(), alias).orElse(null);
    }

    /**
     * Located by alias, which is what Keycloak enforces uniqueness on and what provisioning writes. See
     * {@link KeycloakOrganizations#findByAlias} for why the lookup cannot be {@code ?search=}.
     */
    private Map<String, Object> getOrganization(String organizationId) {
        return KeycloakOrganizations.findByAlias(restClient, props.realm(), organizationId).orElse(null);
    }

    private Set<String> getSupportedMapperTypes(String alias) {
        var types = restClient.get()
                .uri("/admin/realms/{realm}/identity-provider/instances/{alias}/mapper-types", props.realm(), alias)
                .retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {
                });
        return types == null ? Set.of() : types.keySet();
    }

    /** Attribute name to whether the realm declares it multivalued. Presence of the key is the declaration itself. */
    private Map<String, Boolean> getDeclaredProfileAttributes() {
        var profile = restClient.get().uri("/admin/realms/{realm}/users/profile", props.realm()).retrieve()
                .body(UserProfile.class);
        if (profile == null || profile.attributes() == null) {
            return Map.of();
        }
        return profile.attributes().stream().collect(Collectors.toMap(ProfileAttribute::name,
                a -> Boolean.TRUE.equals(a.multivalued()), (first, second) -> first));
    }

    /** The slice of Keycloak's user profile representation this class reads. */
    private record UserProfile(List<ProfileAttribute> attributes) {
    }

    private record ProfileAttribute(String name, Boolean multivalued) {
    }
}
