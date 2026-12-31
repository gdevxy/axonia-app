package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import dev.axonia.broker.adapter.out.keycloak.KeycloakBrokerMappers.IdpMapper;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheck;

/**
 * The rules a provisioned connection must satisfy, as pure functions over what Keycloak reported.
 *
 * <p>
 * Separated from {@link KeycloakBrokerVerifier}, which owns the admin-API reads and the order the rules run in. Keeping
 * the rules free of HTTP is what lets each one be read, and tested, as a plain statement about configuration.
 *
 * <p>
 * The rule this class encodes: <strong>every key provisioning writes gets an assertion here.</strong> Asserting only
 * that the identity provider and its mappers exist is what let eight separate SAML defects ship under a green
 * "Verified" badge; a provisioning key without a matching check here is how the ninth ships.
 */
public final class BrokerConfigAssertions {

    private BrokerConfigAssertions() {
    }

    /** Runs checks in order and returns the first violation, or {@link ConnectionCheck#ok()} if there is none. */
    static ConnectionCheck firstViolation(List<Supplier<ConnectionCheck>> checks) {
        for (var check : checks) {
            var outcome = check.get();
            if (outcome != null && !outcome.healthy()) {
                return outcome;
            }
        }
        return ConnectionCheck.ok();
    }

    // -------------------------------------------------------------------------
    // Mappers
    // -------------------------------------------------------------------------

    static ConnectionCheck mappersPresent(BrokerVerification v) {
        for (var mapper : v.intended()) {
            if (v.installed().stream().noneMatch(m -> mapper.name().equals(m.name()))) {
                return ConnectionCheck.unhealthy("mapper " + mapper.name() + " is not provisioned on " + v.alias());
            }
        }
        return null;
    }

    static ConnectionCheck mappersCurrent(BrokerVerification v) {
        for (var mapper : v.intended()) {
            if (v.installed().stream().noneMatch(m -> mapper.name().equals(m.name()) && mapper.matchedBy(m))) {
                return ConnectionCheck.unhealthy("mapper " + mapper.name() + " on " + v.alias()
                        + " is not set up as provisioning writes it; saving the connection renews it");
            }
        }
        return null;
    }

    static ConnectionCheck mappersHealthy(BrokerVerification v, Set<String> supportedTypes,
            Map<String, Boolean> declaredMultivalued) {
        for (var mapper : v.installed()) {
            var violation = mapperHealth(mapper, supportedTypes, declaredMultivalued);
            if (violation != null) {
                return violation;
            }
        }
        return null;
    }

    /**
     * Keycloak returns 201 for a mapper type it does not know and never runs it, and it silently discards writes to
     * attributes the realm's declarative user profile does not declare. Both failures shipped once.
     */
    private static ConnectionCheck mapperHealth(IdpMapper mapper, Set<String> supportedTypes,
            Map<String, Boolean> declaredMultivalued) {
        if (!supportedTypes.contains(mapper.identityProviderMapper())) {
            return ConnectionCheck.unhealthy("mapper " + mapper.name() + " has type " + mapper.identityProviderMapper()
                    + ", which this connection's provider does not support");
        }
        var imported = mapper.config() == null ? null : mapper.config().get("user.attribute");
        if (imported == null) {
            return null;
        }
        if (!declaredMultivalued.containsKey(imported)) {
            return ConnectionCheck.unhealthy("user profile does not declare attribute " + imported + " imported by "
                    + mapper.name() + "; Keycloak discards the import silently");
        }
        if ("groups".equals(imported) && !Boolean.TRUE.equals(declaredMultivalued.get(imported))) {
            return ConnectionCheck.unhealthy("user profile attribute groups must be multivalued");
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Provider configuration
    // -------------------------------------------------------------------------

    static ConnectionCheck providerConfig(BrokerVerification v, Map<String, Object> idp,
            String keycloakOrganizationId) {
        var config = configOf(idp);
        return firstViolation(List.of(() -> enabled(v, idp), () -> organizationBinding(v, idp, keycloakOrganizationId),
                () -> connectionMarker(v, config), () -> BrokerSuccessionKeys.consistent(v, config),
                () -> SamlBrokerConfigAssertions.of(v, config), () -> OidcBrokerConfigAssertions.of(v, config)));
    }

    /**
     * The provider must be linked to the connection's own Organization, as the {@code MANAGED} link provisioning
     * writes. Keycloak reports the links on the provider representation itself, which is the same fact the
     * organization's identity-provider list carries and is cheaper to read. A link to any other Organization does not
     * count: a provider serving no domain is selected by nothing else that would notice it sits in the wrong one.
     */
    private static ConnectionCheck organizationBinding(BrokerVerification v, Map<String, Object> idp,
            String keycloakOrganizationId) {
        var links = OrganizationLink.of(idp);
        if (links.isEmpty()) {
            return ConnectionCheck.unhealthy("identity provider " + v.alias()
                    + " is not linked to an organization; email-domain routing cannot select it");
        }
        var link = links.stream().filter(l -> l.organizationId().equals(keycloakOrganizationId)).findFirst();
        if (link.isEmpty()) {
            return ConnectionCheck.unhealthy(
                    "identity provider " + v.alias() + " is not linked to organization " + v.spec().organizationId()
                            + " (linked to " + links.stream().map(OrganizationLink::organizationId).toList() + ")");
        }
        if (!link.get().isManaged()) {
            return ConnectionCheck.unhealthy("identity provider " + v.alias() + " is linked to its organization as "
                    + link.get().membershipType() + " without the managed membership provisioning writes");
        }
        return null;
    }

    /**
     * Every alias of a connection must name that connection, or a member crossing between two of them is not recognised
     * and is created as a second person - roadmap 0074's whole failure, arriving silently.
     *
     * <p>
     * A wrong value is asserted as hard as a missing one. A provider marked with another connection's base alias would
     * make a member of this connection linkable into that one.
     */
    private static ConnectionCheck connectionMarker(BrokerVerification v, Map<String, String> config) {
        return requireConfig(v, config, KeycloakIdentityBrokerAdapter.CONNECTION_KEY, v.spec().baseAlias());
    }

    private static ConnectionCheck enabled(BrokerVerification v, Map<String, Object> idp) {

        return v.inUse() && Boolean.FALSE.equals(idp.get("enabled"))
                ? ConnectionCheck.unhealthy("identity provider " + v.alias()
                        + " is disabled, so it signs nobody in; saving its sign-in settings enables it")
                : null;
    }

    static ConnectionCheck requireConfig(BrokerVerification v, Map<String, String> config, String key,
            String expected) {
        var actual = config.get(key);
        if (!expected.equals(actual)) {
            return ConnectionCheck.unhealthy("identity provider " + v.alias() + " config " + key + " is "
                    + (actual == null ? "not set" : actual) + ", expected " + expected);
        }
        return null;
    }

    static ConnectionCheck requirePresent(BrokerVerification v, Map<String, String> config, String key) {
        var actual = config.get(key);
        if (actual == null || actual.isBlank()) {
            return ConnectionCheck.unhealthy("identity provider " + v.alias() + " config " + key + " is not set");
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> configOf(Map<String, Object> idp) {
        return idp.get("config") instanceof Map<?, ?> config ? (Map<String, String>) config : Map.of();
    }
}
