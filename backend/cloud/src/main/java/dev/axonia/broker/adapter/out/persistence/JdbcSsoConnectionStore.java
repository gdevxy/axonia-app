package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.ConnectionTestUpdate;
import dev.axonia.broker.application.MetadataCheckUpdate;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SecretExpiry;
import dev.axonia.broker.domain.SsoConnectionHealth;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.GraphConsent;
import dev.axonia.identity.api.IdpProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Every display enum column the sign-in and SCIM paths never parsed before they shared this mapping - health, consent,
 * the last test's outcome and detail, the secret's expiry - reads a name its enum no longer knows as absent (or as the
 * enum's {@code UNKNOWN}) with a warning, so one stale display value cannot stop the Organization signing in. A value
 * read this way is written back as that fallback on the record's next save. The protocol and the status stay strict:
 * the domain branches on both, and the status is {@code NOT NULL}. A save writes {@code provider} and
 * {@code email_domains} back in canonical form: V90 canonicalised every row, so a non-canonical value is drift, not
 * data.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JdbcSsoConnectionStore implements SsoConnectionStore {

    private final SsoConnectionRepository repository;

    @Override
    @Transactional(readOnly = true)
    public List<SsoConnectionRecord> findByOrganizationId(String organizationId) {

        return repository.findByOrganizationId(organizationId).stream().map(JdbcSsoConnectionStore::toRecord).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SsoConnectionRecord> findByOrganizationIdAndId(String organizationId, Long id) {

        return repository.findByOrganizationIdAndId(organizationId, id).map(JdbcSsoConnectionStore::toRecord);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SsoConnectionRecord> findByOrganizationIdAndKeycloakIdpAlias(String organizationId,
            String keycloakIdpAlias) {

        return repository.findByOrganizationIdAndKeycloakIdpAlias(organizationId, keycloakIdpAlias)
                .map(JdbcSsoConnectionStore::toRecord);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SsoConnectionRecord> findByOrganizationIdAndSucceedsConnectionId(String organizationId,
            Long succeedsConnectionId) {

        return repository.findByOrganizationIdAndSucceedsConnectionId(organizationId, succeedsConnectionId).stream()
                .map(JdbcSsoConnectionStore::toRecord).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SsoConnectionRecord> findByOrganizationIdAndTenantProvedAtNotNull(String organizationId) {

        return repository.findByOrganizationIdAndTenantProvedAtNotNull(organizationId).stream()
                .map(JdbcSsoConnectionStore::toRecord).toList();
    }

    @Override
    @Transactional
    public void stampTenantProvedAt(String organizationId, Long id, Instant provedAt) {

        repository.stampTenantProvedAt(organizationId, id, provedAt);
    }

    @Override
    @Transactional
    public void stampTestResult(ConnectionTestUpdate update, Instant testedAt) {

        repository.stampTestResult(update, testedAt);
    }

    @Override
    @Transactional
    public void stampMetadataCheck(MetadataCheckUpdate update, Instant checkedAt) {

        repository.stampMetadataCheck(update, checkedAt);
    }

    @Override
    @Transactional
    public void stampExpiryWarning(String organizationId, Long id, Integer thresholdDays) {

        repository.stampExpiryWarning(organizationId, id, thresholdDays);
    }

    @Override
    @Transactional
    public SsoConnectionRecord save(SsoConnectionRecord connection) {

        return toRecord(repository.save(toEntity(connection)));
    }

    @Override
    @Transactional
    public void deleteById(Long id) {

        repository.deleteById(id);
    }

    static SsoConnectionRecord toRecord(SsoConnectionEntity entity) {

        return SsoConnectionRecord.builder().id(entity.getId()).organizationId(entity.getOrganizationId())
                .protocol(storedOrNull(SsoProtocol.class, entity.getProtocol())).displayName(entity.getDisplayName())
                .status(storedOrNull(SsoConnectionStatus.class, entity.getStatus()))
                .emailDomains(domainsOf(entity.getEmailDomains())).keycloakIdpAlias(entity.getKeycloakIdpAlias())
                .provider(IdpProvider.fromStoredName(entity.getProvider())).aadTenantId(entity.getAadTenantId())
                .health(tolerant(SsoConnectionHealth.class, entity.getHealth(), SsoConnectionHealth.UNKNOWN))
                .healthDetail(entity.getHealthDetail()).healthCheckedAt(entity.getHealthCheckedAt())
                .graphConsent(tolerant(GraphConsent.class, entity.getGraphConsent(), null, GraphConsent.UNKNOWN))
                .graphConsentDetail(entity.getGraphConsentDetail())
                .graphConsentCheckedAt(entity.getGraphConsentCheckedAt()).tenantProvedAt(entity.getTenantProvedAt())
                .samlTrustRoot(SamlTrustRoot.storedOrNull(entity.getSamlTrustRoot()))
                .succeedsConnectionId(entity.getSucceedsConnectionId())
                .successionClosesAt(entity.getSuccessionClosesAt()).successionClosedAt(entity.getSuccessionClosedAt())
                .successionMatchedTotal(entity.getSuccessionMatchedTotal())
                .lastTestOutcome(tolerant(ConnectionTestOutcome.class, entity.getLastTestOutcome(), null))
                .lastTestDetail(tolerant(ConnectionTestFailure.class, entity.getLastTestDetail(), null))
                .lastTestAt(entity.getLastTestAt()).oidcIssuer(entity.getOidcIssuer())
                .samlSsoUrl(entity.getSamlSsoUrl()).issuerReachable(entity.getIssuerReachable())
                .issuerCheckedAt(entity.getIssuerCheckedAt()).samlMetadataUrl(entity.getSamlMetadataUrl())
                .metadataReachable(entity.getMetadataReachable()).metadataCheckedAt(entity.getMetadataCheckedAt())
                .metadataConfirmedAt(entity.getMetadataConfirmedAt()).providerClientId(entity.getProviderClientId())
                .callbackAcknowledgedAt(entity.getCallbackAcknowledgedAt())
                .oidcSecretExpiry(tolerant(SecretExpiry.class, entity.getOidcSecretExpiry(), SecretExpiry.UNKNOWN))
                .oidcSecretExpiresAt(entity.getOidcSecretExpiresAt())
                .expiryWarnedThresholdDays(entity.getExpiryWarnedThresholdDays()).createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt()).version(entity.getVersion()).build();
    }

    static SsoConnectionEntity toEntity(SsoConnectionRecord source) {

        return SsoConnectionEntity.builder().id(source.getId()).organizationId(source.getOrganizationId())
                .protocol(nameOf(source.getProtocol())).displayName(source.getDisplayName())
                .status(nameOf(source.getStatus())).emailDomains(joined(source.getEmailDomains()))
                .keycloakIdpAlias(source.getKeycloakIdpAlias()).provider(nameOf(source.getProvider()))
                .aadTenantId(source.getAadTenantId()).health(nameOf(source.getHealth()))
                .healthDetail(source.getHealthDetail()).healthCheckedAt(source.getHealthCheckedAt())
                .graphConsent(nameOf(source.getGraphConsent())).graphConsentDetail(source.getGraphConsentDetail())
                .graphConsentCheckedAt(source.getGraphConsentCheckedAt()).tenantProvedAt(source.getTenantProvedAt())
                .samlTrustRoot(SamlTrustRoot.storedNameOf(source.getSamlTrustRoot()))
                .succeedsConnectionId(source.getSucceedsConnectionId())
                .successionClosesAt(source.getSuccessionClosesAt()).successionClosedAt(source.getSuccessionClosedAt())
                .successionMatchedTotal(source.getSuccessionMatchedTotal())
                .lastTestOutcome(nameOf(source.getLastTestOutcome())).lastTestDetail(nameOf(source.getLastTestDetail()))
                .lastTestAt(source.getLastTestAt()).oidcIssuer(source.getOidcIssuer())
                .samlSsoUrl(source.getSamlSsoUrl()).issuerReachable(source.getIssuerReachable())
                .issuerCheckedAt(source.getIssuerCheckedAt()).samlMetadataUrl(source.getSamlMetadataUrl())
                .metadataReachable(source.getMetadataReachable()).metadataCheckedAt(source.getMetadataCheckedAt())
                .metadataConfirmedAt(source.getMetadataConfirmedAt()).providerClientId(source.getProviderClientId())
                .callbackAcknowledgedAt(source.getCallbackAcknowledgedAt())
                .oidcSecretExpiry(nameOf(source.getOidcSecretExpiry()))
                .oidcSecretExpiresAt(source.getOidcSecretExpiresAt())
                .expiryWarnedThresholdDays(source.getExpiryWarnedThresholdDays()).createdAt(source.getCreatedAt())
                .updatedAt(source.getUpdatedAt()).version(source.getVersion()).build();
    }

    private static <E extends Enum<E>> E storedOrNull(Class<E> type, String storedName) {

        return storedName == null ? null : Enum.valueOf(type, storedName);
    }

    private static <E extends Enum<E>> E tolerant(Class<E> type, String storedName, E fallback) {

        return tolerant(type, storedName, fallback, fallback);
    }

    private static <E extends Enum<E>> E tolerant(Class<E> type, String storedName, E whenAbsent, E whenUnknown) {

        if (storedName == null) {
            return whenAbsent;
        }
        try {
            return Enum.valueOf(type, storedName);
        } catch (IllegalArgumentException unknown) {
            log.warn("Unknown stored {} '{}', reading it as {}", type.getSimpleName(), storedName, whenUnknown);
            return whenUnknown;
        }
    }

    private static String nameOf(Enum<?> value) {

        return value == null ? null : value.name();
    }

    private static List<String> domainsOf(String joined) {

        return Optional.ofNullable(joined)
                .map(domains -> StringUtils.hasText(domains) ? List.of(domains.split(",")) : List.<String>of())
                .orElse(null);
    }

    private static String joined(List<String> domains) {

        return domains == null ? null : String.join(",", domains);
    }
}
