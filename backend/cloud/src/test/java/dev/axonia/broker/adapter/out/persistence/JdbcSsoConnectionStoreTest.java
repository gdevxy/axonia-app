package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.ConnectionTestUpdate;
import dev.axonia.broker.application.MetadataCheckUpdate;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SecretExpiry;
import dev.axonia.broker.domain.SsoConnectionHealth;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.GraphConsent;
import dev.axonia.identity.api.IdpProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class JdbcSsoConnectionStoreTest {

    private static final SsoConnectionEntity STORED = SsoConnectionEntity.builder().id(1L)
            .organizationId("organizationId-value").protocol("SAML").displayName("displayName-value").status("ENABLED")
            .emailDomains("acme.example,acme.co.uk").keycloakIdpAlias("keycloakIdpAlias-value").provider("ENTRA")
            .aadTenantId("aadTenantId-value").health("UNHEALTHY").healthDetail("healthDetail-value")
            .healthCheckedAt(Instant.parse("2026-03-11T10:00:00Z")).graphConsent("INCOMPLETE")
            .graphConsentDetail("graphConsentDetail-value").graphConsentCheckedAt(Instant.parse("2026-06-14T10:00:00Z"))
            .tenantProvedAt(Instant.parse("2026-07-15T10:00:00Z")).samlTrustRoot("DESCRIPTOR_URL")
            .succeedsConnectionId(18L).successionClosesAt(Instant.parse("2026-01-18T10:00:00Z"))
            .successionClosedAt(Instant.parse("2026-02-19T10:00:00Z")).successionMatchedTotal(21L)
            .lastTestOutcome("FAILED").lastTestDetail("ACCESS_DENIED").lastTestAt(Instant.parse("2026-06-13T10:00:00Z"))
            .oidcIssuer("oidcIssuer-value").samlSsoUrl("samlSsoUrl-value").issuerReachable(true)
            .issuerCheckedAt(Instant.parse("2026-01-17T10:00:00Z")).samlMetadataUrl("samlMetadataUrl-value")
            .metadataReachable(true).metadataCheckedAt(Instant.parse("2026-04-10T10:00:00Z"))
            .metadataConfirmedAt(Instant.parse("2026-05-11T10:00:00Z")).providerClientId("providerClientId-value")
            .callbackAcknowledgedAt(Instant.parse("2026-07-13T10:00:00Z")).oidcSecretExpiry("DATED")
            .oidcSecretExpiresAt(Instant.parse("2026-09-15T10:00:00Z")).expiryWarnedThresholdDays(30)
            .createdAt(Instant.parse("2026-02-17T10:00:00Z")).updatedAt(Instant.parse("2026-03-18T10:00:00Z"))
            .version(40L).build();

    private static final SsoConnectionRecord MAPPED = SsoConnectionRecord.builder().id(1L)
            .organizationId("organizationId-value").protocol(SsoProtocol.SAML).displayName("displayName-value")
            .status(SsoConnectionStatus.ENABLED).emailDomains(List.of("acme.example", "acme.co.uk"))
            .keycloakIdpAlias("keycloakIdpAlias-value").provider(IdpProvider.ENTRA).aadTenantId("aadTenantId-value")
            .health(SsoConnectionHealth.UNHEALTHY).healthDetail("healthDetail-value")
            .healthCheckedAt(Instant.parse("2026-03-11T10:00:00Z")).graphConsent(GraphConsent.INCOMPLETE)
            .graphConsentDetail("graphConsentDetail-value").graphConsentCheckedAt(Instant.parse("2026-06-14T10:00:00Z"))
            .tenantProvedAt(Instant.parse("2026-07-15T10:00:00Z")).samlTrustRoot(SamlTrustRoot.DESCRIPTOR_URL)
            .succeedsConnectionId(18L).successionClosesAt(Instant.parse("2026-01-18T10:00:00Z"))
            .successionClosedAt(Instant.parse("2026-02-19T10:00:00Z")).successionMatchedTotal(21L)
            .lastTestOutcome(ConnectionTestOutcome.FAILED).lastTestDetail(ConnectionTestFailure.ACCESS_DENIED)
            .lastTestAt(Instant.parse("2026-06-13T10:00:00Z")).oidcIssuer("oidcIssuer-value")
            .samlSsoUrl("samlSsoUrl-value").issuerReachable(true).issuerCheckedAt(Instant.parse("2026-01-17T10:00:00Z"))
            .samlMetadataUrl("samlMetadataUrl-value").metadataReachable(true)
            .metadataCheckedAt(Instant.parse("2026-04-10T10:00:00Z"))
            .metadataConfirmedAt(Instant.parse("2026-05-11T10:00:00Z")).providerClientId("providerClientId-value")
            .callbackAcknowledgedAt(Instant.parse("2026-07-13T10:00:00Z")).oidcSecretExpiry(SecretExpiry.DATED)
            .oidcSecretExpiresAt(Instant.parse("2026-09-15T10:00:00Z")).expiryWarnedThresholdDays(30)
            .createdAt(Instant.parse("2026-02-17T10:00:00Z")).updatedAt(Instant.parse("2026-03-18T10:00:00Z"))
            .version(40L).build();

    private static final SsoConnectionEntity STALE_DISPLAY = STORED.toBuilder().health("WOBBLY").graphConsent("ASKED")
            .lastTestOutcome("MAYBE").lastTestDetail("RENAMED_FAILURE").oidcSecretExpiry("SOMEDAY").build();

    @Mock
    private SsoConnectionRepository repository;

    @InjectMocks
    private JdbcSsoConnectionStore sut;

    @Test
    void readsMapEveryRowTheRepositoryAnswers() {

        when(repository.findByOrganizationId("acme")).thenReturn(List.of(STORED));
        when(repository.findByOrganizationIdAndId("acme", 1L)).thenReturn(Optional.of(STORED));
        when(repository.findByOrganizationIdAndKeycloakIdpAlias("acme", "acme-sso")).thenReturn(Optional.of(STORED));
        when(repository.findByOrganizationIdAndSucceedsConnectionId("acme", 2L)).thenReturn(List.of(STORED));
        when(repository.findByOrganizationIdAndTenantProvedAtNotNull("acme")).thenReturn(List.of(STORED));

        assertThat(sut.findByOrganizationId("acme")).singleElement().usingRecursiveComparison().isEqualTo(MAPPED);
        assertThat(sut.findByOrganizationIdAndId("acme", 1L)).get().usingRecursiveComparison().isEqualTo(MAPPED);
        assertThat(sut.findByOrganizationIdAndKeycloakIdpAlias("acme", "acme-sso")).get().usingRecursiveComparison()
                .isEqualTo(MAPPED);
        assertThat(sut.findByOrganizationIdAndSucceedsConnectionId("acme", 2L)).singleElement()
                .usingRecursiveComparison().isEqualTo(MAPPED);
        assertThat(sut.findByOrganizationIdAndTenantProvedAtNotNull("acme")).singleElement().usingRecursiveComparison()
                .isEqualTo(MAPPED);
    }

    @Test
    void targetedWritesReachTheRepositoryUnchanged() {

        var test = ConnectionTestUpdate.builder().organizationId("acme").connectionId(1L).build();
        var metadata = MetadataCheckUpdate.builder().organizationId("acme").connectionId(1L).url("https://idp")
                .reachable(true).build();
        var at = Instant.parse("2026-10-10T10:00:00Z");

        sut.stampTenantProvedAt("acme", 1L, at);
        sut.stampTestResult(test, at);
        sut.stampMetadataCheck(metadata, at);
        sut.stampExpiryWarning("acme", 1L, 7);
        sut.deleteById(1L);

        verify(repository).stampTenantProvedAt("acme", 1L, at);
        verify(repository).stampTestResult(test, at);
        verify(repository).stampMetadataCheck(metadata, at);
        verify(repository).stampExpiryWarning("acme", 1L, 7);
        verify(repository).deleteById(1L);
    }

    @Test
    void saveWritesEveryFieldAndAnswersWithWhatWasStored() {

        var captor = ArgumentCaptor.forClass(SsoConnectionEntity.class);
        when(repository.save(captor.capture())).thenReturn(STORED);

        var actual = sut.save(MAPPED);

        assertThat(captor.getValue()).usingRecursiveComparison().isEqualTo(STORED);
        assertThat(actual).usingRecursiveComparison().isEqualTo(MAPPED);
    }

    @Test
    void aDisplayColumnHoldingANameItsEnumNoLongerKnowsStillAnswersTheOrganizationsConnections() {

        when(repository.findByOrganizationId("acme")).thenReturn(List.of(STALE_DISPLAY));

        var actual = sut.findByOrganizationId("acme");

        assertThat(actual).singleElement()
                .extracting(SsoConnectionRecord::getStatus, SsoConnectionRecord::getHealth,
                        SsoConnectionRecord::getGraphConsent, SsoConnectionRecord::getLastTestOutcome,
                        SsoConnectionRecord::getLastTestDetail, SsoConnectionRecord::getOidcSecretExpiry,
                        SsoConnectionRecord::getProtocol)
                .containsExactly(SsoConnectionStatus.ENABLED, SsoConnectionHealth.UNKNOWN, GraphConsent.UNKNOWN, null,
                        null, SecretExpiry.UNKNOWN, SsoProtocol.SAML);
    }

    @Test
    void aTolerantlyReadDisplayValueIsWrittenBackAsItsFallbackOnTheNextSave() {

        var captor = ArgumentCaptor.forClass(SsoConnectionEntity.class);
        when(repository.findByOrganizationIdAndId("acme", 1L)).thenReturn(Optional.of(STALE_DISPLAY));
        when(repository.save(captor.capture())).thenReturn(STORED);

        sut.save(sut.findByOrganizationIdAndId("acme", 1L).orElseThrow());

        assertThat(captor.getValue())
                .extracting(SsoConnectionEntity::getStatus, SsoConnectionEntity::getHealth,
                        SsoConnectionEntity::getGraphConsent, SsoConnectionEntity::getLastTestOutcome,
                        SsoConnectionEntity::getLastTestDetail, SsoConnectionEntity::getOidcSecretExpiry)
                .containsExactly("ENABLED", "UNKNOWN", "UNKNOWN", null, null, "UNKNOWN");
    }

    @Test
    void anUnknownProtocolStaysAnError() {

        var stale = STORED.toBuilder().protocol("CAS").build();

        assertThatIllegalArgumentException().isThrownBy(() -> JdbcSsoConnectionStore.toRecord(stale));
    }

    @Test
    void anUnknownStatusStaysAnError() {

        var stale = STORED.toBuilder().status("RETIRED").build();

        assertThatIllegalArgumentException().isThrownBy(() -> JdbcSsoConnectionStore.toRecord(stale));
    }

    @Test
    void absentColumnsReadBackAsWhatEachFieldMeansByAbsence() {

        var empty = SsoConnectionEntity.builder().provider(null).health(null).oidcSecretExpiry(null).build();

        var actual = JdbcSsoConnectionStore.toRecord(empty);

        assertThat(actual)
                .extracting(SsoConnectionRecord::getProtocol, SsoConnectionRecord::getStatus,
                        SsoConnectionRecord::getEmailDomains, SsoConnectionRecord::getProvider,
                        SsoConnectionRecord::getHealth, SsoConnectionRecord::getGraphConsent,
                        SsoConnectionRecord::getSamlTrustRoot, SsoConnectionRecord::getLastTestOutcome,
                        SsoConnectionRecord::getLastTestDetail, SsoConnectionRecord::getOidcSecretExpiry)
                .containsExactly(null, null, null, IdpProvider.GENERIC_OIDC, SsoConnectionHealth.UNKNOWN, null, null,
                        null, null, SecretExpiry.UNKNOWN);
    }

    @Test
    void absentFieldsWriteAbsentColumns() {

        var empty = SsoConnectionRecord.builder().provider(null).health(null).oidcSecretExpiry(null).build();

        var actual = JdbcSsoConnectionStore.toEntity(empty);

        assertThat(actual)
                .extracting(SsoConnectionEntity::getProtocol, SsoConnectionEntity::getStatus,
                        SsoConnectionEntity::getEmailDomains, SsoConnectionEntity::getProvider,
                        SsoConnectionEntity::getHealth, SsoConnectionEntity::getGraphConsent,
                        SsoConnectionEntity::getSamlTrustRoot, SsoConnectionEntity::getLastTestOutcome,
                        SsoConnectionEntity::getLastTestDetail, SsoConnectionEntity::getOidcSecretExpiry)
                .containsOnlyNulls();
    }

    @Test
    void aBlankDomainColumnReadsAsNoDomainsAndNoDomainsWriteBackBlank() {

        var actual = JdbcSsoConnectionStore.toRecord(STORED.toBuilder().emailDomains(" ").build());

        assertThat(actual.getEmailDomains()).isEmpty();
        assertThat(JdbcSsoConnectionStore.toEntity(actual).getEmailDomains()).isEmpty();
    }

    @Test
    void aProviderNameTheCatalogueNoLongerHoldsReadsAsGenericOidc() {

        var actual = JdbcSsoConnectionStore.toRecord(STORED.toBuilder().provider("KEYCLOAK").build());

        assertThat(actual.getProvider()).isEqualTo(IdpProvider.GENERIC_OIDC);
    }
}
