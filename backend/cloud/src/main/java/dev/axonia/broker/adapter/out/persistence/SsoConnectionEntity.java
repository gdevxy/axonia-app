package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import dev.axonia.broker.domain.SecretExpiry;
import dev.axonia.broker.domain.SsoConnectionHealth;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.persistence.Entity;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/** The {@code sso_connection} row of {@link SsoConnectionRecord}, which says what each column means. */
@Getter
@Builder(toBuilder = true)
@ToString
@Table("sso_connection")
public class SsoConnectionEntity implements Entity {

    @Id
    private Long id;

    private String organizationId;
    private String protocol; // SsoProtocol name
    private String displayName;
    private String status; // SsoConnectionStatus name
    private String emailDomains; // comma-joined; mapper splits/joins
    private String keycloakIdpAlias;

    @Builder.Default
    private String provider = IdpProvider.GENERIC_OIDC.name(); // IdpProvider name

    private String aadTenantId;

    @Builder.Default
    private String health = SsoConnectionHealth.UNKNOWN.name(); // SsoConnectionHealth name
    private String healthDetail;
    private Instant healthCheckedAt;

    private String graphConsent; // GraphConsent name
    private String graphConsentDetail;
    private Instant graphConsentCheckedAt;
    private Instant tenantProvedAt;
    private String samlTrustRoot;
    private Long succeedsConnectionId;

    private Instant successionClosesAt;

    private Instant successionClosedAt;
    private Long successionMatchedTotal;
    private String lastTestOutcome; // ConnectionTestOutcome name
    private String lastTestDetail; // ConnectionTestFailure name
    private Instant lastTestAt;
    private String oidcIssuer;
    private String samlSsoUrl;
    private Boolean issuerReachable;
    private Instant issuerCheckedAt;
    private String samlMetadataUrl;
    private Boolean metadataReachable;
    private Instant metadataCheckedAt;
    private Instant metadataConfirmedAt;
    private String providerClientId;
    private Instant callbackAcknowledgedAt;
    @Builder.Default
    private String oidcSecretExpiry = SecretExpiry.UNKNOWN.name(); // SecretExpiry name
    private Instant oidcSecretExpiresAt;
    private Integer expiryWarnedThresholdDays;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Version
    private Long version;
}
