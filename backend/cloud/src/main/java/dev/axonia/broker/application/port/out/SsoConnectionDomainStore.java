package dev.axonia.broker.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.axonia.broker.application.RouteTestUpdate;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;

/** Where each connection's routed domains, one alias each, are kept. */
public interface SsoConnectionDomainStore {

    List<SsoConnectionDomainRecord> findBySsoConnectionId(Long ssoConnectionId);

    List<SsoConnectionDomainRecord> findByOrganizationId(String organizationId);

    Optional<SsoConnectionDomainRecord> findByOrganizationIdAndKeycloakIdpAlias(String organizationId, String alias);

    void deleteBySsoConnectionId(Long ssoConnectionId);

    /** Records what the last brokered sign-in test through one derived alias said, on that alias's own row. */
    void stampRouteTestResult(RouteTestUpdate update, Instant testedAt);

    void saveAll(List<SsoConnectionDomainRecord> domains);

    void deleteAll(List<SsoConnectionDomainRecord> domains);
}
