package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.GraphConsent;
import dev.axonia.identity.api.GraphConsentProbe;
import dev.axonia.identity.api.GraphConsentProbe.ConsentVerdict;
import dev.axonia.identity.api.IdpProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class EntraConsentAssemblerTest {

    private static final String TENANT = "11111111-2222-3333-4444-555555555555";

    private static final Instant CHECKED_AT = Instant.parse("2026-08-08T00:00:00Z");

    @Mock
    private GraphConsentProbe consentProbe;

    @Mock
    private EntraTenantProof tenantProof;

    @Mock
    private Clock clock;

    @InjectMocks
    private EntraConsentAssembler sut;

    @BeforeEach
    void setUp() {

        lenient().when(clock.instant()).thenReturn(CHECKED_AT);
        lenient().when(tenantProof.graphReadsAllowed(any())).thenReturn(true);
    }

    // ── withConsent ──────────────────────────────────────────────────────────

    @Test
    void withConsent_nonEntraConnection_isReturnedUnchangedWithoutProbing() {

        // given
        var entity = entraConnection().toBuilder().provider(IdpProvider.GENERIC_OIDC).build();

        // when
        var result = sut.withConsent(entity);

        // then
        assertThat(result).isSameAs(entity);
        verify(consentProbe, never()).check(any());
    }

    @Test
    void withConsent_entraConnection_stampsTheProbedVerdict() {

        // given
        var entity = entraConnection();
        when(consentProbe.check(TENANT))
                .thenReturn(new ConsentVerdict(GraphConsent.INCOMPLETE, "not granted: ProfilePhoto.Read.All"));

        // when
        var result = sut.withConsent(entity);

        // then
        assertThat(result.getGraphConsent()).isEqualTo(GraphConsent.INCOMPLETE);
        assertThat(result.getGraphConsentDetail()).contains("ProfilePhoto.Read.All");
        assertThat(result.getGraphConsentCheckedAt()).isEqualTo(CHECKED_AT);
    }

    @Test
    void withConsent_entraConnectionWithNoConsent_stampsAbsent() {

        // given
        var entity = entraConnection();
        when(consentProbe.check(TENANT)).thenReturn(new ConsentVerdict(GraphConsent.ABSENT, "AADSTS700016"));

        // when
        var result = sut.withConsent(entity);

        // then
        assertThat(result.getGraphConsent()).isEqualTo(GraphConsent.ABSENT);
        assertThat(result.getGraphConsentDetail()).isEqualTo("AADSTS700016");
    }

    @Test
    void withConsent_probeThrows_degradesToUnknownRatherThanPropagating() {

        // given - a 200 with no access_token (captive portal, misbehaving proxy, Entra anomaly) throws a bare
        // IllegalStateException out of EntraGraphTokenSource.fetchToken, uncaught by GraphConsentProbe.check;
        // consent must never be able to fail the create/update/verify it rides along with
        var entity = entraConnection();
        when(consentProbe.check(TENANT))
                .thenThrow(new IllegalStateException("Entra token endpoint returned no access_token for tenant"));

        // when
        var result = sut.withConsent(entity);

        // then - the connection is still saveable, with consent degraded rather than the exception propagating
        assertThat(result.getGraphConsent()).isEqualTo(GraphConsent.UNKNOWN);
        assertThat(result.getGraphConsentDetail()).contains("no access_token");
        assertThat(result.getGraphConsentCheckedAt()).isEqualTo(CHECKED_AT);
    }

    /**
     * The probe mints a client-credentials token against the named tenant's own Microsoft endpoint and reports back
     * whether that tenant has consented to axonia's app. Run on a directory nobody has shown this Organization owns, it
     * is both an outbound call it has no business making and the exact reconnaissance somebody claiming another
     * company's directory would need.
     */
    @Test
    void withConsent_entraConnectionWhoseTenantIsUnproved_isNotProbedAtAll() {

        // given
        var entity = entraConnection();
        when(tenantProof.graphReadsAllowed(entity)).thenReturn(false);

        // when
        var result = sut.withConsent(entity);

        // then
        verify(consentProbe, never()).check(any());
        assertThat(result.getGraphConsent()).isEqualTo(GraphConsent.UNKNOWN);
        assertThat(result.getGraphConsentDetail()).isEqualTo(EntraConsentAssembler.UNPROVED_TENANT_DETAIL);
        assertThat(result.getGraphConsentCheckedAt()).isEqualTo(CHECKED_AT);
    }

    /**
     * A SAML connection is not waiting for a sign-in, it is waiting for nothing: Keycloak validates its assertions
     * against a certificate the administrator supplied, so nothing arriving over it proves who owns the directory.
     * Repeating the OIDC wording here would send that administrator to do something that can never work.
     */
    @Test
    void withConsent_entraSamlConnection_saysWhySigningInWouldNotHelp() {

        // given
        var entity = entraConnection().toBuilder().protocol(SsoProtocol.SAML).build();
        when(tenantProof.graphReadsAllowed(entity)).thenReturn(false);

        // when
        var result = sut.withConsent(entity);

        // then
        verify(consentProbe, never()).check(any());
        assertThat(result.getGraphConsent()).isEqualTo(GraphConsent.UNKNOWN);
        assertThat(result.getGraphConsentDetail()).isEqualTo(EntraConsentAssembler.SAML_TENANT_DETAIL);
    }

    // ── consentUrlOf ─────────────────────────────────────────────────────────

    @Test
    void consentUrlOf_entraConnection_isTheProbesUrlForItsTenant() {

        // given
        var url = "https://login.microsoftonline.com/" + TENANT + "/adminconsent?client_id=app-client-id";
        when(consentProbe.consentUrlFor(TENANT)).thenReturn(url);

        // when / then
        assertThat(sut.consentUrlOf(entraConnection())).isEqualTo(url);
    }

    @Test
    void consentUrlOf_nonEntraConnection_isNull() {

        // given
        var entity = entraConnection().toBuilder().provider(IdpProvider.GENERIC_OIDC).build();

        // when / then
        assertThat(sut.consentUrlOf(entity)).isNull();
    }

    @Test
    void consentUrlOf_entraConnectionWithNoTenant_isNull() {

        // given
        var entity = entraConnection().toBuilder().aadTenantId(null).build();

        // when / then
        assertThat(sut.consentUrlOf(entity)).isNull();
        verify(consentProbe, never()).consentUrlFor(any());
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private static SsoConnectionRecord entraConnection() {

        return SsoConnectionRecord.builder().id(1L).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName("Acme Entra").status(SsoConnectionStatus.ENABLED).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-entra").provider(IdpProvider.ENTRA).aadTenantId(TENANT).build();
    }
}
