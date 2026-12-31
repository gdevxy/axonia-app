package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;

import dev.axonia.broker.adapter.out.keycloak.KeycloakBrokerMappers.IdpMapper;
import dev.axonia.broker.adapter.out.keycloak.KeycloakBrokerMappers.MapperSpec;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheckSpec;
import lombok.Builder;

/**
 * One verification run's inputs: the connection being checked, what provisioning intended it to look like, and what
 * Keycloak currently holds.
 *
 * @param spec
 *            the connection under verification
 * @param write
 *            the single provider of that connection this run checks
 * @param installed
 *            the mappers Keycloak currently holds for the connection
 * @param intended
 *            the mappers provisioning intends the connection to carry
 * @param expectedSpEntityId
 *            this deployment's SAML Service Provider entity id, which the provider's {@code entityId} must equal
 * @param inUse
 *            whether the provider must be enabled: one being written is enabled only after its verification
 */
@Builder
record BrokerVerification(ConnectionCheckSpec spec, ProviderWrite write, List<IdpMapper> installed,
        List<MapperSpec> intended, String expectedSpEntityId, boolean inUse) {

    String alias() {
        return write.alias();
    }

    /**
     * The email domain this provider must be routing, or null when it routes none.
     *
     * <p>
     * One verification run covers exactly one provider, so there is one domain to assert or none at all. A connection
     * claiming several domains carries one provider per domain and is verified once per provider, each run asserting
     * the domain its own provider was given.
     */
    String expectedDomain() {
        return write.domain();
    }
}
