package dev.axonia.broker.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.axonia.broker.application.ConnectionTestUpdate;
import dev.axonia.broker.application.MetadataCheckUpdate;
import dev.axonia.broker.domain.SsoConnectionRecord;

/**
 * Where an Organization's SSO connections are kept. The {@code stamp*} writes are targeted: they leave {@code version}
 * and {@code updated_at} alone, so a background or verdict write never collides with an administrator's edit.
 */
public interface SsoConnectionStore {

    List<SsoConnectionRecord> findByOrganizationId(String organizationId);

    Optional<SsoConnectionRecord> findByOrganizationIdAndId(String organizationId, Long id);

    Optional<SsoConnectionRecord> findByOrganizationIdAndKeycloakIdpAlias(String organizationId,
            String keycloakIdpAlias);

    /** The Organization's connections declaring that they succeed this one - in practice never more than one. */
    List<SsoConnectionRecord> findByOrganizationIdAndSucceedsConnectionId(String organizationId,
            Long succeedsConnectionId);

    /** The Organization's connections that have proved a Microsoft directory. */
    List<SsoConnectionRecord> findByOrganizationIdAndTenantProvedAtNotNull(String organizationId);

    /** Stamps the Entra tenant proof, and only onto a connection that does not already carry one. */
    void stampTenantProvedAt(String organizationId, Long id, Instant provedAt);

    void stampTestResult(ConnectionTestUpdate update, Instant testedAt);

    void stampMetadataCheck(MetadataCheckUpdate update, Instant checkedAt);

    void stampExpiryWarning(String organizationId, Long id, Integer thresholdDays);

    SsoConnectionRecord save(SsoConnectionRecord connection);

    void deleteById(Long id);
}
