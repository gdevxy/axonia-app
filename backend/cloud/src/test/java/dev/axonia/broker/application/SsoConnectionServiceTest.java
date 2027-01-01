package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.broker.adapter.out.http.SamlMetadataSource;
import dev.axonia.broker.adapter.out.persistence.DuplicateAliasGuard;
import dev.axonia.broker.api.ConnectionReadiness;
import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.application.port.out.OpenIdDiscovery;
import dev.axonia.broker.application.port.out.OpenIdDiscovery.OpenIdProvider;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.ConnectionRoute;
import dev.axonia.broker.domain.ConnectionSuccession;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.ProvedDomain;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SecretExpiry;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionHealth;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoConnectionRecordMother;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.DirectoryGroupKeys;
import dev.axonia.identity.api.GraphConsent;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class SsoConnectionServiceTest {

    @Mock
    private SsoConnectionStore repository;

    @Mock
    private IdentityBrokerAdmin identityBrokerAdmin;

    @Mock
    private AuthorizationGate gate;

    @Mock
    private ClaimsReader claimsReader;

    @Mock
    private DirectoryGroupKeys rekeyer;

    @Spy
    private EntraTenantGuard entraTenantGuard = new EntraTenantGuard();

    @Mock
    private EntraConsentAssembler consentAssembler;

    @Mock
    private DuplicateAliasGuard duplicateAliasGuard;

    @Mock
    private EmailDomainClaims emailDomainClaims;

    @Mock
    private SsoConnectionDomainStore routeRepository;

    @Mock
    private ConnectionTestTickets tickets;

    @Mock
    private ConnectionTestVerdict testVerdict;

    @Mock
    private OpenIdDiscovery discovery;

    /**
     * Mocked rather than real: what an open succession forbids doing to its predecessor is
     * {@code SuccessionServiceTest}'s to pin. What belongs here is only that this class asks, and asks before anything
     * destructive has happened - which a real collaborator would hide behind its own no-op answer.
     */
    @Mock
    private SuccessionService successions;

    /**
     * The descriptor fetch is a port and is mocked; {@link SamlMetadataUrlSource} over it is real, for the reason the
     * routing collaborator is. What is pinned below is which connection shape derives a URL, which one is allowed to
     * supply one, and what a write records when the customer's provider does or does not answer - all of which would
     * become restatements of a stub if the source itself were mocked.
     */
    @Mock
    private SamlMetadataSource samlMetadataSource;

    @Mock
    private OrganizationRegistry organizations;

    /**
     * The issuer check is real over a mocked {@link OpenIdDiscovery}, for the reason the routing collaborator is real
     * over a mocked repository: mocking the check itself would make every assertion below a restatement of its own
     * stub, and what is being pinned is which protocol asks the network at all and what counts as an answer.
     */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-09-05T09:00:00Z"), ZoneOffset.UTC);

    /**
     * The routing collaborator is real rather than mocked, over a mocked route repository. Mocking it would make every
     * fan-out assertion below a restatement of its own stub: which domains route, under which aliases, and which
     * aliases a write retires is the behaviour these tests exist to pin.
     */
    private SsoConnectionService sut;

    private final List<String> lockedOrganizations = new ArrayList<>();

    @BeforeEach
    void setUp() {

        sut = new SsoConnectionService(repository, identityBrokerAdmin, gate, claimsReader, rekeyer, entraTenantGuard,
                consentAssembler, duplicateAliasGuard,
                new ConnectionRouting(routeRepository, emailDomainClaims, lockedOrganizations::add,
                        mock(EmailDomainRelease.class), organizations),
                emailDomainClaims, tickets, testVerdict, new ConnectionIssuerCheck(discovery, CLOCK),
                new SamlMetadataUrlSource(samlMetadataSource), discovery, successions, CLOCK);

        lenient().when(claimsReader.read())
                .thenReturn(IdentityClaims.builder().organizationId("default").userId("u1").build());
        // Every save runs consentAssembler.withConsent(); default to a pass-through so tests that only care about
        // health/tenant behaviour are unaffected by it.
        lenient().when(consentAssembler.withConsent(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(organizations.organizationExists("default")).thenReturn(true);
        // Nothing is verified unless a test says so, which is the state every Organization starts in.
        lenient().when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord());
        // No connection is a succession's predecessor unless a test says so, so every alias is the cleanup's to remove.
        lenient().when(successions.aliasesSafeToDestroy(any(), any())).thenAnswer(inv -> inv.getArgument(1));
    }

    // ── list ──────────────────────────────────────────────────────────────────

    @Test
    void list_requiresIdpConnectionRead() {

        // given
        when(repository.findByOrganizationId("default")).thenReturn(List.of());

        // when
        sut.list();

        // then
        verify(gate).requirePermission(SsoAccess.READ);
    }

    @Test
    void list_returnsMappedConnections() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationId("default")).thenReturn(List.of(entity));

        // when
        var actual = sut.list();

        // then
        assertThat(actual).hasSize(1);
        var conn = actual.get(0);
        assertThat(conn.id()).isEqualTo(1L);
        assertThat(conn.displayName()).isEqualTo("Acme Okta");
        assertThat(conn.protocol()).isEqualTo(SsoProtocol.OIDC);
        assertThat(conn.status()).isEqualTo(SsoConnectionStatus.ENABLED);
        assertThat(conn.emailDomains()).containsExactly("acme.example");
        assertThat(conn.keycloakIdpAlias()).isEqualTo("acme-okta");
    }

    @Test
    void list_forbidden_throwsForbiddenException() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.READ);

        // then
        assertThatThrownBy(() -> sut.list()).isInstanceOf(ForbiddenException.class);
        verify(repository, never()).findByOrganizationId(any());
    }

    // ── one ───────────────────────────────────────────────────────────────────

    @Test
    void one_requiresIdpConnectionRead() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        // when
        sut.one(1L);

        // then
        verify(gate).requirePermission(SsoAccess.READ);
    }

    @Test
    void one_returnsMappedConnectionWithDerivedReadiness() {

        // given - never tested, so NOT_REACHABLE even though the connection is ENABLED
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        // when
        var actual = sut.one(1L);

        // then
        assertThat(actual.id()).isEqualTo(1L);
        assertThat(actual.displayName()).isEqualTo("Acme Okta");
        assertThat(actual.readiness()).isEqualTo(ConnectionReadiness.NOT_REACHABLE);
    }

    @Test
    void one_forbidden_throwsForbiddenException() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.READ);

        // then
        assertThatThrownBy(() -> sut.one(1L)).isInstanceOf(ForbiddenException.class);
        verify(repository, never()).findByOrganizationIdAndId(any(), any());
    }

    @Test
    void one_notFound_throwsNotFoundException() {

        // given
        when(repository.findByOrganizationIdAndId("default", 99L)).thenReturn(Optional.empty());

        // then
        assertThatThrownBy(() -> sut.one(99L)).isInstanceOf(NotFoundException.class);
    }

    // ── delete ────────────────────────────────────────────────────────────────

    @Test
    void delete_requiresIdpConnectionWrite() {

        // given
        when(repository.findByOrganizationIdAndId("default", 1L))
                .thenReturn(Optional.of(enabledOidcEntity(1L, "X", List.of(), "x")));

        // when
        sut.delete(1L);

        // then
        verify(gate).requirePermission(SsoAccess.WRITE);
    }

    @Test
    void delete_forbidden_throwsForbiddenException() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);

        // then
        assertThatThrownBy(() -> sut.delete(1L)).isInstanceOf(ForbiddenException.class);
        verify(repository, never()).deleteById(any());
    }

    @Test
    void delete_notFound_throwsNotFoundException() {

        // given
        when(repository.findByOrganizationIdAndId("default", 99L)).thenReturn(Optional.empty());

        // then
        assertThatThrownBy(() -> sut.delete(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void delete_callsBrokerThenDeletesRow() {

        // given
        var entity = enabledOidcEntity(1L, "Acme", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        // when
        sut.delete(1L);

        // then
        verify(duplicateAliasGuard).requireSoleHolder("acme-okta");
        verify(identityBrokerAdmin).removeConnection("default", List.of("acme-okta", "acme-okta--acme-example"));
        verify(repository).deleteById(1L);
        assertThat(lockedOrganizations).as("a delete raced a sibling's routing write").containsExactly("default");
    }

    /**
     * A legacy bare alias two Organizations both hold. Owning the row is true of both of them, so the ownership checks
     * this delete already passes say nothing, and the removal would take the other Organization's identity provider out
     * of the realm with it.
     */
    @Test
    void delete_aliasAnotherOrganizationAlsoHolds_isRefusedBeforeTheBrokerIsTouched() {

        // given
        var entity = enabledOidcEntity(1L, "Acme", List.of("acme.example"), "okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        doThrow(new ConflictException("SSO_ALIAS_SHARED", "alias 'okta' is claimed by more than one Organization"))
                .when(duplicateAliasGuard).requireSoleHolder("okta");

        // when/then
        assertThatThrownBy(() -> sut.delete(1L)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_ALIAS_SHARED");
        verify(identityBrokerAdmin, never()).removeConnection(any(), any());
        verify(repository, never()).deleteById(any());
    }

    /**
     * The predecessor of an open succession, and the reason this refusal cannot wait for the foreign key. The broker
     * removal runs first and destroys every one of this connection's identity providers, taking every
     * {@code federated_identity} row on them - which is the evidence the succession matches against. Only then would
     * {@code ON DELETE RESTRICT} fire and roll the database back. Keycloak does not roll back, so the guard has to run
     * before the broker is touched at all.
     */
    @Test
    void delete_aConnectionASuccessionNamesAsItsPredecessor_isRefusedBeforeTheBrokerIsTouched() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        doThrow(new ValidationException("SSO_SUCCESSION_PREDECESSOR_IN_USE", "a succession names it")).when(successions)
                .refuseIfASuccessionNamesThisPredecessor(entity);

        // when/then
        assertThatThrownBy(() -> sut.delete(1L)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_SUCCESSION_PREDECESSOR_IN_USE");
        verify(identityBrokerAdmin, never()).removeConnection(any(), any());
        verify(emailDomainClaims, never()).revokeVouchedBy(any(), any());
        verify(repository, never()).deleteById(any());
    }

    // ── parseMetadata ─────────────────────────────────────────────────────────

    @Test
    void parseMetadata_requiresIdpConnectionWrite() {

        // when/then - parse() will throw BadSsoMetadataException on invalid XML, but gate check fires first
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);

        assertThatThrownBy(() -> sut.parseMetadata("<xml/>")).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void parseMetadata_validXml_returnsParsedFields() {

        // when - gate allows; valid metadata XML is parsed and fields returned
        var xml = """
                <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                      <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                    <SingleSignOnService
                        Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST" Location="https://idp.acme/saml/sso"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""";

        var result = sut.parseMetadata(xml);

        assertThat(result.entityId()).isEqualTo("https://idp.acme/sso");
        assertThat(result.ssoUrl()).isEqualTo("https://idp.acme/saml/sso");
        assertThat(result.signingCertificates()).containsExactly("MIIBcert");
        verify(gate).requirePermission(SsoAccess.WRITE);
    }

    // ── create ────────────────────────────────────────────────────────────────

    @Test
    void create_requiresIdpConnectionWrite() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);

        // when/then
        var request = oidcRequest("Acme", List.of("acme.example"), "https://acme.okta.com", "cid", "sec");
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ForbiddenException.class);
        verify(repository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(names = {"OIDC", "SAML"})
    void create_inAnOrganizationThatIsGone_savesNothing(SsoProtocol protocol) {

        // given
        when(organizations.organizationExists("default")).thenReturn(false);
        var request = protocol == SsoProtocol.OIDC
                ? oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec")
                : new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                        IdpProvider.GENERIC_SAML, null,
                        new SsoProviderConfig(null, null, "https://idp.acme/metadata", null));
        lenient().when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata"))
                .thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(NotFoundException.class);
        verify(repository, never()).save(any());
        verifyNoInteractions(identityBrokerAdmin);
        assertThat(lockedOrganizations).containsExactly("default");
    }

    @Test
    void create_persistsDraftThenCallsBrokerThenFlipsToEnabled() {

        // given
        var oidcRequest = oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec");
        var draft = SsoConnectionRecord.builder().id(10L).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName("Acme Okta").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-okta").build();
        var enabled = draft.toBuilder().status(SsoConnectionStatus.ENABLED).build();
        when(repository.save(any())).thenReturn(draft).thenReturn(enabled);

        // when
        var result = sut.create(oidcRequest);

        // then - ordering: save DRAFT → upsertConnection → save ENABLED
        var order = inOrder(repository, identityBrokerAdmin);
        order.verify(repository).save(any());
        order.verify(identityBrokerAdmin).upsertConnection(any());
        order.verify(repository).save(any());
        assertThat(result.status()).isEqualTo(SsoConnectionStatus.ENABLED);
        // the enabled-flip entity is always run through the consent assembler, not just on the ENTRA-flavoured paths
        verify(consentAssembler).withConsent(any());
    }

    @Test
    void create_entraProvider_persistsProviderAndTenant() {

        // given
        var request = entraOidcRequest(TENANT);
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        var actual = sut.create(request);

        // then
        assertThat(actual.provider()).isEqualTo(IdpProvider.ENTRA);
        assertThat(actual.aadTenantId()).isEqualTo("11111111-2222-3333-4444-555555555555");
    }

    @Test
    void create_absentProviderOnAnOidcBody_persistsGenericOidc() {

        // given - the shipped frontend posts no provider at all
        var request = new CreateSsoConnectionRequest(SsoProtocol.OIDC, "Acme Okta", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null),
                        null));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        // when
        var actual = sut.create(request);

        // then
        assertThat(actual.provider()).isEqualTo(IdpProvider.GENERIC_OIDC);
        assertThat(actual.aadTenantId()).isNull();
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getProvider)
                .containsOnly(IdpProvider.GENERIC_OIDC);
    }

    /**
     * The decision that kept {@code OKTA} and {@code GOOGLE} in the catalogue after their tiles were cut, pinned by the
     * only thing that can pin it: a write.
     *
     * <p>
     * Neither has a preset that survives contact, so no console flow produces either value. What that costs is the
     * ability to say a connection is an Okta one at all, which is why the values stayed: what a connection <em>is</em>
     * and what the console <em>offers</em> are different questions. Nothing normalises a named vendor down to the
     * generic entry for its protocol, and without a test saying so, the enum values and the three javadocs promising
     * this would be the whole of the evidence.
     */
    @Test
    void create_vendorWithNoCatalogueTile_persistsTheVendorTheBodyNames() {

        // given - the body a caller writes directly against the API, naming a vendor the tiles do not offer
        var request = new CreateSsoConnectionRequest(SsoProtocol.OIDC, "Acme Okta", List.of("acme.example"),
                IdpProvider.OKTA, null,
                new SsoProviderConfig(
                        new SsoProviderConfig.OidcConfig("https://acme.okta.com/oauth2/default", "cid", "sec", null),
                        null));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        // when
        var actual = sut.create(request);

        // then - stored as Okta, not folded into GENERIC_OIDC, and carrying no directory it never claimed
        assertThat(actual.provider()).isEqualTo(IdpProvider.OKTA);
        assertThat(actual.aadTenantId()).isNull();
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getProvider).containsOnly(IdpProvider.OKTA);
    }

    @Test
    void create_absentProviderOnASamlBody_persistsGenericSaml() {

        // given - the same body with no provider, on the protocol whose generic entry is the other one. The stored
        // vendor is all a SAML row has to say what it speaks, so normalising it to the OIDC entry would mislabel it
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"), null, null,
                new SsoProviderConfig(null, "  "));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);
        when(repository.save(captor.capture())).thenAnswer(i -> i.getArgument(0));

        // when
        var actual = sut.create(request);

        // then
        assertThat(actual.provider()).isEqualTo(IdpProvider.GENERIC_SAML);
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getProvider)
                .containsOnly(IdpProvider.GENERIC_SAML);
    }

    @Test
    void create_entraProviderWithoutTenant_throwsValidationException() {

        // given
        var request = entraOidcRequest("  ");

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining("aadTenantId");
        verify(repository, never()).save(any());
    }

    @Test
    void create_entraProviderWithNullTenant_throwsValidationException() {

        // given
        var request = entraOidcRequest(null);

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH");
        verify(repository, never()).save(any());
    }

    @Test
    void create_nonEntraProviderCarryingATenant_throwsValidationException() {

        // given - only the ENTRA path checks the tenant against the login target, so a GENERIC_OIDC body naming another
        // customer's tenant would skip the Microsoft-host allowlist entirely and still claim the tenant's unique slot
        var request = new CreateSsoConnectionRequest(SsoProtocol.OIDC, "Acme Okta", List.of("acme.example"),
                IdpProvider.GENERIC_OIDC, TENANT, new SsoProviderConfig(
                        new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null));

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining("aadTenantId")
                .hasMessageContaining("GENERIC_OIDC");
        verify(repository, never()).save(any());
    }

    @Test
    void create_nonEntraProviderCarryingABlankTenant_persistsNoTenant() {

        // given - a blank tenant claims no directory, so it is normalised away rather than rejected
        var request = new CreateSsoConnectionRequest(SsoProtocol.OIDC, "Acme Okta", List.of("acme.example"),
                IdpProvider.GENERIC_OIDC, "  ", new SsoProviderConfig(
                        new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        // when
        var actual = sut.create(request);

        // then
        assertThat(actual.aadTenantId()).isNull();
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getAadTenantId).containsOnlyNulls();
    }

    // ── Entra tenant is bound to the login target (C-1) ───────────────────────

    /**
     * The pairing an administrator used to have to get right twice is now one value stated once. What the row records
     * as its login target is what axonia built from the directory id, so the two cannot disagree.
     */
    @Test
    void create_entra_derivesTheIssuerFromTheDirectoryIdAndStoresIt() {

        // given - the body carries no issuer at all
        var request = entraOidcRequest(TENANT);
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        // when
        sut.create(request);

        // then - and the same string is what Keycloak is told to broker to
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getOidcIssuer)
                .containsOnly("https://login.microsoftonline.com/" + TENANT + "/v2.0");
        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(spec.capture());
        assertThat(spec.getValue().providerConfig()).containsEntry("issuer",
                "https://login.microsoftonline.com/" + TENANT + "/v2.0");
    }

    /**
     * The end of the walk, checked at the layer that actually broke it.
     *
     * <p>
     * Keycloak's Admin API discovers nothing for itself - it stores an identity provider exactly as it is handed over -
     * so a write that omits the authorization endpoint provisions a connection whose first sign-in dies with
     * {@code couldNotSendAuthenticationRequestMessage} before the customer's provider is contacted at all. Every OIDC
     * connection axonia created went in that way, and no broker-login test saw it because they all drive
     * {@code customer-acme}, an identity provider hand-written into the realm import file with these keys already set.
     * So this asserts on the spec the service hands the broker rather than on a sign-in through a fixture.
     */
    @Test
    void create_oidc_handsTheBrokerTheEndpointsTheProviderPublished() {

        // given
        when(discovery.providerAt("https://acme.okta.com", "cid"))
                .thenReturn(Optional.of(new OpenIdProvider("https://acme.okta.com", "https://acme.okta.com/authorize",
                        "https://acme.okta.com/token", "https://acme.okta.com/keys")));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);

        // when
        sut.create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec"));

        // then
        verify(identityBrokerAdmin).upsertConnection(spec.capture());
        assertThat(spec.getValue().providerConfig())
                .containsEntry("authorizationUrl", "https://acme.okta.com/authorize")
                .containsEntry("tokenUrl", "https://acme.okta.com/token").containsEntry("validateSignature", "true");
    }

    /**
     * A discovery document is a stranger's JSON, and two of the three endpoints in it are addresses <strong>Keycloak
     * itself</strong> dereferences - the token POST and the key-set GET - from inside the private network, where
     * {@code PublicAddresses} never sees the request. An administrator can point a connection at any issuer, so the
     * document behind it is attacker-authored input, and copying its endpoints over unchecked hands that attacker the
     * scheme, host and port of a request made from inside the deployment.
     *
     * <p>
     * Refused rather than dropped. A document that named no endpoint at all leaves the keys absent and the connection
     * saved, because a provider being briefly down must not cost an administrator their work; a document that answered
     * and named an address off the public internet is not an outage, it is a deterministic fault in what the provider
     * publishes, and saying so names the field a silent drop would leave nobody able to find.
     */
    @Test
    void create_oidcProviderPublishingAnEndpointOffThePublicInternet_isRefused() {

        // given - a reachable public issuer whose own document points the broker back into the private network
        when(discovery.providerAt("https://acme.okta.com", "cid"))
                .thenReturn(Optional.of(new OpenIdProvider("https://acme.okta.com", "https://acme.okta.com/authorize",
                        "http://10.0.0.5:8080/token", "https://acme.okta.com/keys")));

        // when/then
        assertThatThrownBy(() -> sut
                .create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec")))
                .isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_DISCOVERY_ENDPOINT_INVALID")
                .hasMessageContaining("token endpoint");
        verify(identityBrokerAdmin, never()).upsertConnection(any());
        verify(repository, never()).save(any());
    }

    /**
     * Which document a provider serves can depend on who is asking, so the client id has to reach the port rather than
     * stop at the mapper. Entra publishes an app registration's custom signing key only in the document fetched for
     * that registration, and Keycloak handed the generic key set refuses every token that application signs. What that
     * costs the fetch is {@code HttpOpenIdDiscovery}'s to compose; this asserts only that it is asked at all.
     */
    @Test
    void create_oidc_asksTheProviderWhatItPublishesToThisApplication() {

        // given
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(entraOidcRequest(TENANT));

        // then
        verify(discovery).providerAt("https://login.microsoftonline.com/" + TENANT + "/v2.0", "cid");
    }

    /**
     * Refused rather than quietly replaced with the derived value. An API client that still sends an issuer believes it
     * chose where its users sign in, and letting the write succeed would leave it believing that.
     */
    @Test
    void create_entraBodyStillCarryingAnIssuer_throwsValidationException() {

        // given - the value sent is even the correct one; it is refused for being sent at all
        var request = entraOidcRequest(TENANT, "https://login.microsoftonline.com/" + TENANT + "/v2.0");

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining("issuer");
        verify(repository, never()).save(any());
    }

    /**
     * The host allowlist used to be the only thing standing between an attacker-authored issuer and a claimed tenant.
     * It still stands, and this is now refused a step earlier: an Entra body has no issuer to author.
     */
    @Test
    void create_entraBodyCarryingAnAttackerAuthoredIssuer_throwsValidationException() {

        // given - the victim's tenant id is public, and the issuer names a host the attacker controls
        var request = entraOidcRequest(VICTIM_TENANT, "https://attacker.example/" + VICTIM_TENANT + "/v2.0");

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH");
        verify(repository, never()).save(any());
    }

    /**
     * The derived issuer carries the directory id exactly as it was typed, so an upper-case one produces an upper-case
     * issuer. {@link dev.axonia.broker.domain.EntraTenantBinding} compares case-insensitively, which is what makes the
     * pair still bind.
     */
    @Test
    void create_entraDirectoryIdInUpperCase_isAccepted() {

        // given
        var request = entraOidcRequest(TENANT.toUpperCase(java.util.Locale.ROOT));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        var actual = sut.create(request);

        // then
        assertThat(actual.provider()).isEqualTo(IdpProvider.ENTRA);
    }

    @Test
    void create_entraSamlMetadataBoundToTenant_isAccepted() {

        // given
        var request = entraSamlRequest(TENANT, entraSamlMetadata(TENANT));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        var actual = sut.create(request);

        // then
        assertThat(actual.aadTenantId()).isEqualTo(TENANT);
    }

    /**
     * The blank-tenant refusal inside {@link EntraTenantGuard} lives on SAML, and only on SAML.
     * {@code OidcIssuerSource} refuses an OIDC body with no directory id a step earlier, because it has nothing to
     * derive a sign-in address from; a SAML body carries its login target in metadata instead, so nothing refuses it
     * before the guard does. Naming that here rather than letting the line quietly go uncovered: an Entra connection
     * with no directory is one whose Graph calls would target nothing, whatever it speaks.
     */
    @Test
    void create_entraSamlWithoutTenant_throwsValidationException() {

        // given - metadata bound to a real tenant, and no aadTenantId claiming it
        var request = entraSamlRequest("  ", entraSamlMetadata(TENANT));

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining("aadTenantId");
        verify(repository, never()).save(any());
    }

    @Test
    void create_entraSamlMetadataNamingAnotherTenant_throwsValidationException() {

        // given
        var request = entraSamlRequest(TENANT, entraSamlMetadata("99999999-9999-9999-9999-999999999999"));

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining(TENANT);
        verify(repository, never()).save(any());
    }

    // ── the login target must be a Microsoft host (C-1) ───────────────────────

    @Test
    void create_entraSamlMetadataOnAnAttackerAuthoredHost_throwsValidationException() {

        // given - the metadata XML is client-pasted and unsigned, so the entity id is attacker-chosen
        var request = entraSamlRequest(VICTIM_TENANT, samlMetadata("https://attacker.example/" + VICTIM_TENANT + "/",
                "https://attacker.example/" + VICTIM_TENANT + "/saml2"));

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH");
        verify(repository, never()).save(any());
    }

    /**
     * The guard still runs, and still refuses, on a string axonia built itself. {@code common} brokers every tenant, so
     * the issuer derived from it names no single customer directory and
     * {@link dev.axonia.broker.domain.EntraTenantBinding} declines to bind it.
     */
    @Test
    void create_entraMultiTenantPlaceholderAsTenantId_throwsValidationException() {

        // given
        var request = entraOidcRequest("common");

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH");
        verify(repository, never()).save(any());
    }

    @Test
    void create_entraSamlMetadataOnMicrosoftHosts_isAccepted() {

        // given
        var request = entraSamlRequest(TENANT, entraSamlMetadata(TENANT));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        var actual = sut.create(request);

        // then
        assertThat(actual.aadTenantId()).isEqualTo(TENANT);
    }

    // ── update ────────────────────────────────────────────────────────────────

    @Test
    void update_requiresIdpConnectionWrite() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);

        // when/then
        var request = new UpdateSsoConnectionRequest("Acme", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://issuer", "cid", "sec", null), null));
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void update_notFound_throwsNotFoundException() {

        // given
        when(repository.findByOrganizationIdAndId("default", 99L)).thenReturn(Optional.empty());

        // when/then
        var request = new UpdateSsoConnectionRequest("Acme", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://issuer", "cid", "sec", null), null));
        assertThatThrownBy(() -> sut.update(99L, request)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void update_persistsDraftThenCallsBrokerThenFlipsToEnabled() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        var draft = entity.toBuilder().displayName("Acme Okta Updated").status(SsoConnectionStatus.DRAFT)
                .emailDomains(List.of("acme.example", "acme.corp")).build();
        var enabled = draft.toBuilder().status(SsoConnectionStatus.ENABLED).build();
        when(repository.save(any())).thenReturn(draft).thenReturn(enabled);

        var request = new UpdateSsoConnectionRequest("Acme Okta Updated", List.of("acme.example", "acme.corp"), null,
                null, new SsoProviderConfig(
                        new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null));

        // when
        var result = sut.update(1L, request);

        // then - ordering: save DRAFT → upsertConnection → save ENABLED
        var order = inOrder(repository, identityBrokerAdmin);
        order.verify(repository).save(any());
        order.verify(identityBrokerAdmin).upsertConnection(any());
        order.verify(repository).save(any());
        assertThat(result.status()).isEqualTo(SsoConnectionStatus.ENABLED);
        assertThat(result.displayName()).isEqualTo("Acme Okta Updated");
        // the enabled-flip entity is always run through the consent assembler, not just on the ENTRA-flavoured paths
        verify(consentAssembler).withConsent(any());
        // the stored alias, not the request, is what gets checked for a second holder
        verify(duplicateAliasGuard).requireSoleHolder("acme-okta");
    }

    /**
     * The derivation reaching the model a console reads, not only the predicate that computes it. The defect was
     * invisible at field level: every step but Connect was green, the chip said Live, and the walk still would not
     * finish.
     */
    @Test
    void one_derivesTheOidcHandoverFromAPassedSignInTestWithNoAttestation() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .callbackAcknowledgedAt(null).lastTestOutcome(ConnectionTestOutcome.PASSED).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        // then
        assertThat(sut.one(1L).callbackHandedOver()).isTrue();
    }

    /**
     * {@code routes} and {@code routedDomains} are one derivation: the second is read off the first in {@code toModel},
     * so they can never name different domains. The base alias's route reads its proof from the connection's own
     * {@code lastTest*} columns - a test that passed before the first domain existed still proves that route - and a
     * derived route reads its own row.
     */
    @Test
    void one_routesMirrorRoutedDomainsAndTheBaseRouteReadsTheConnectionsOwnTest() {

        // given - both domains proved and provisioned; the connection's own test passed, the derived route's failed
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example", "acme.co.uk"));
        var testedAt = Instant.parse("2026-09-08T08:00:00Z");
        var routeTestedAt = Instant.parse("2026-09-09T09:00:00Z");
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example", "acme.co.uk"), "acme-okta").toBuilder()
                .lastTestOutcome(ConnectionTestOutcome.PASSED).lastTestAt(testedAt).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(routeRepository.findBySsoConnectionId(1L)).thenReturn(List.of(routeRow(1L, "acme.example", "acme-okta"),
                routeRow(1L, "acme.co.uk", "acme-okta--acme-co-uk").toBuilder()
                        .lastTestOutcome(ConnectionTestOutcome.FAILED.name())
                        .lastTestDetail(ConnectionTestFailure.ACCESS_DENIED.name()).lastTestAt(routeTestedAt).build()));

        // when
        var actual = sut.one(1L);

        // then
        assertThat(actual.routes()).containsExactly(
                new ConnectionRoute("acme.example", "acme-okta", ConnectionTestOutcome.PASSED, null, testedAt),
                new ConnectionRoute("acme.co.uk", "acme-okta--acme-co-uk", ConnectionTestOutcome.FAILED,
                        "ACCESS_DENIED", routeTestedAt));
        assertThat(actual.routedDomains()).containsExactly("acme.example", "acme.co.uk");
    }

    /**
     * Nothing writes a base-alias row's own columns, but the rule is on the read: whatever such a row carried, the base
     * route's proof is the connection's, so an untested connection has an unproved base route.
     */
    @Test
    void one_aBaseAliasRouteIgnoresWhateverItsOwnRowSays() {

        // given
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example"));
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(routeRepository.findBySsoConnectionId(1L)).thenReturn(List.of(routeRow(1L, "acme.example", "acme-okta")
                .toBuilder().lastTestOutcome(ConnectionTestOutcome.PASSED.name())
                .lastTestAt(Instant.parse("2026-09-09T09:00:00Z")).build()));

        // when
        var actual = sut.one(1L);

        // then
        assertThat(actual.routes()).containsExactly(new ConnectionRoute("acme.example", "acme-okta", null, null, null));
    }

    /** A row whose domain is declared but no longer proved is a reservation, not a route - so it is not in routes. */
    @Test
    void list_routesNameOnlyTheDomainsCurrentlyRouting() {

        // given - acme.example's proof has lapsed but its base-alias row survives; acme.co.uk is still proved
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.co.uk"));
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example", "acme.co.uk"), "acme-okta");
        when(repository.findByOrganizationId("default")).thenReturn(List.of(entity));
        when(routeRepository.findBySsoConnectionId(1L)).thenReturn(List.of(routeRow(1L, "acme.example", "acme-okta"),
                routeRow(1L, "acme.co.uk", "acme-okta--acme-co-uk")));

        // when
        var actual = sut.list().get(0);

        // then
        assertThat(actual.routes()).extracting(ConnectionRoute::domain).containsExactly("acme.co.uk");
        assertThat(actual.routedDomains()).containsExactly("acme.co.uk");
    }

    @Test
    void updateDetails_requiresIdpConnectionWrite() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);

        // when/then
        var request = new UpdateConnectionDetailsRequest("Acme", List.of("acme.example"));
        assertThatThrownBy(() -> sut.updateDetails(1L, request)).isInstanceOf(ForbiddenException.class);
    }

    /**
     * The write that has no credential to carry, so it must never reach the one that demands one. An
     * {@code upsertConnection} here would hand Keycloak an empty provider configuration and take the customer's stored
     * secret out of the realm on a rename.
     */
    @Test
    void updateDetails_reroutesWithoutEverUpsertingTheProvider() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenReturn(
                entity.toBuilder().displayName("Acme Renamed").emailDomains(List.of("acme.example")).build());

        // when
        var result = sut.updateDetails(1L, new UpdateConnectionDetailsRequest("Acme Renamed", List.of("acme.example")));

        // then
        verify(identityBrokerAdmin).rerouteConnection(any());
        verify(identityBrokerAdmin, never()).upsertConnection(any());
        assertThat(result.displayName()).isEqualTo("Acme Renamed");
        verify(duplicateAliasGuard).requireSoleHolder("acme-okta");
    }

    /**
     * The declaration reaches the routing rows, not only the column. A column write on its own would leave
     * {@code sso_connection_domain} describing the previous declaration, which is the same defect one layer down: the
     * console would report a domain as routing that Keycloak was never told about.
     */
    @Test
    void updateDetails_persistsTheRoutingRowsBeforeReachingTheBroker() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenReturn(entity);

        // when
        sut.updateDetails(1L, new UpdateConnectionDetailsRequest("Acme Okta", List.of("acme.example", "acme.corp")));

        // then
        // routeRepository is the real ConnectionRouting's own store, so the row write is observed where it lands
        var order = inOrder(routeRepository, identityBrokerAdmin, repository);
        order.verify(routeRepository).saveAll(any());
        order.verify(identityBrokerAdmin).rerouteConnection(any());
        order.verify(repository).save(any());
    }

    /**
     * The wider route carries email domains too, so guarding only the narrower one would leave the destructive path
     * open on the route an administrator reaches whenever they re-enter the connection's credentials.
     */
    @Test
    void update_asksWhetherASuccessionHoldsThisConnectionsDomains_beforeTouchingAnything() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example", "acme.co.uk"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        doThrow(new ValidationException("SSO_SUCCESSION_PREDECESSOR_HOLDS_DOMAINS", "a succession holds acme.co.uk"))
                .when(successions).refuseIfPredecessorLosesADomain(entity, List.of("acme.example"));

        // when/then
        var request = oidcUpdateRequest("Acme Okta", List.of("acme.example"));
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("succession");
        verify(identityBrokerAdmin, never()).upsertConnection(any());
        verify(repository, never()).save(any());
    }

    /**
     * The other way a predecessor loses its evidence, and the likelier one: an administrator tidying up the old
     * connection's domain list. Retiring an alias deletes its identity provider and every {@code federated_identity}
     * row on it, and nothing about that path touches {@code sso_connection}, so no foreign key sees it coming. The
     * refusal has to be asked for here, before the reroute that would carry it out.
     */
    @Test
    void updateDetails_asksWhetherASuccessionHoldsThisConnectionsDomains_beforeReroutingIt() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example", "acme.co.uk"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        doThrow(new ValidationException("SSO_SUCCESSION_PREDECESSOR_HOLDS_DOMAINS",
                "acme.co.uk cannot be removed while the succession on Acme Entra names this connection"))
                .when(successions).refuseIfPredecessorLosesADomain(entity, List.of("acme.example"));

        // when/then
        var request = new UpdateConnectionDetailsRequest("Acme Okta", List.of("acme.example"));
        assertThatThrownBy(() -> sut.updateDetails(1L, request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("succession");
        verify(identityBrokerAdmin, never()).rerouteConnection(any());
        verify(routeRepository, never()).deleteAll(any());
        verify(repository, never()).save(any());
    }

    /**
     * A SAML connection saved without metadata is never brokered, which is the ordinary way the console starts one, so
     * renaming it must not depend on a provider existing. The service asks the broker either way; what makes it work is
     * the port refusing to invent a provider and answering that there is nothing to re-point.
     */
    @Test
    void updateDetails_renamesAConnectionThatWasNeverBrokered() {

        // given
        var entity = enabledOidcEntity(1L, "Acme SAML", List.of(), "acme-saml").toBuilder()
                .status(SsoConnectionStatus.DRAFT).protocol(SsoProtocol.SAML).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenReturn(entity.toBuilder().displayName("Acme SAML Renamed").build());

        // when
        var result = sut.updateDetails(1L, new UpdateConnectionDetailsRequest("Acme SAML Renamed", List.of()));

        // then
        assertThat(result.displayName()).isEqualTo("Acme SAML Renamed");
        verify(identityBrokerAdmin).rerouteConnection(any());
        verify(identityBrokerAdmin, never()).upsertConnection(any());
    }

    // ── connection succession ─────────────────────────────────────────────────

    /** The window one customer opened, in the form the row holds it. */
    private static final Instant WINDOW_END = Instant.parse("2026-12-01T00:00:00Z");

    private static SsoConnectionRecord succeedingEntity() {

        return enabledOidcEntity(1L, "Acme Entra", List.of("acme.example"), "acme-entra").toBuilder()
                .succeedsConnectionId(2L).successionClosesAt(WINDOW_END).build();
    }

    private IdentityBrokerAdmin.BrokerRerouteSpec rerouteSpecOf() {

        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerRerouteSpec.class);
        verify(identityBrokerAdmin).rerouteConnection(spec.capture());
        return spec.getValue();
    }

    /**
     * The predecessor's alias is resolved from the row's own {@code succeeds_connection_id}, through an
     * organization-scoped read, and from nothing a request carried. The Keycloak authenticator trusts
     * {@code axonia.succeeds} and cannot tell whether the connection it names belongs to this customer, so an alias
     * that could reach the provider configuration from anywhere else would be an account-takeover primitive.
     */
    @Test
    void updateDetails_carriesTheSuccessionTheRowDeclares() {

        // given
        var entity = succeedingEntity();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.findByOrganizationIdAndId("default", 2L))
                .thenReturn(Optional.of(enabledOidcEntity(2L, "Acme Okta", List.of("old.example"), "acme-okta")));
        when(repository.save(any())).thenReturn(entity);

        // when
        sut.updateDetails(1L, new UpdateConnectionDetailsRequest("Acme Entra", List.of("acme.example")));

        // then
        assertThat(rerouteSpecOf().succeedsBaseAlias()).isEqualTo("acme-okta");
        assertThat(rerouteSpecOf().successionUntil()).isEqualTo(WINDOW_END);
    }

    /**
     * The direction that matters. A reroute takes the succession keys off a provider whose spec declares none, so a
     * window an administrator ended stops matching at the next write - and a rename that passed nothing would take a
     * live one off just as thoroughly, which is why the state travels on every save rather than only on a declaration.
     */
    @Test
    void updateDetails_carriesNoSuccessionOnceAnAdministratorHasClosedTheWindow() {

        // given
        var entity = succeedingEntity().toBuilder().successionClosedAt(Instant.parse("2026-09-09T09:00:00Z")).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenReturn(entity);

        // when
        sut.updateDetails(1L, new UpdateConnectionDetailsRequest("Acme Entra", List.of("acme.example")));

        // then - and the predecessor is never even looked up, which is what pins the branch. Without it the lookup
        // would run, answer Mockito's default empty Optional, and this test would pass on the wrong reason.
        verify(repository, never()).findByOrganizationIdAndId("default", 2L);
        assertThat(rerouteSpecOf().succeedsBaseAlias()).isNull();
        assertThat(rerouteSpecOf().successionUntil()).isNull();
    }

    /**
     * A connection that names itself declares nothing. Nothing writes that column until a succession can be declared,
     * and the write will refuse it, but this is the chokepoint every path to Keycloak passes through: a provider told
     * to look for a returning member on its own aliases would match live members of the connection itself on an address
     * alone, which is exactly what clause 2 exists to prevent.
     */
    @Test
    void updateDetails_carriesNoSuccessionWhenTheRowNamesItself() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Entra", List.of("acme.example"), "acme-entra").toBuilder()
                .succeedsConnectionId(1L).successionClosesAt(WINDOW_END).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenReturn(entity);

        // when
        sut.updateDetails(1L, new UpdateConnectionDetailsRequest("Acme Entra", List.of("acme.example")));

        // then
        assertThat(rerouteSpecOf().succeedsBaseAlias()).isNull();
        assertThat(rerouteSpecOf().successionUntil()).isNull();
    }

    /** A predecessor this Organization does not have declares nothing: the read is scoped, and answers with none. */
    @Test
    void updateDetails_carriesNoSuccessionWhenThePredecessorIsNotThisOrganizations() {

        // given
        var entity = succeedingEntity();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.findByOrganizationIdAndId("default", 2L)).thenReturn(Optional.empty());
        when(repository.save(any())).thenReturn(entity);

        // when
        sut.updateDetails(1L, new UpdateConnectionDetailsRequest("Acme Entra", List.of("acme.example")));

        // then
        assertThat(rerouteSpecOf().succeedsBaseAlias()).isNull();
    }

    /**
     * Which of the predecessor's domains a domain's addresses came from is recorded per domain, so it is read off that
     * domain's own row rather than derived. A connection may carry a domain whose addresses moved beside one whose
     * addresses did not, and the authenticator rewrites on the arriving provider's own key.
     */
    @Test
    void updateDetails_carriesEachRoutesAddressRewriteFromItsOwnRow() {

        // given - one declared domain, proved, whose row records where its addresses came from
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example"));
        var entity = succeedingEntity();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.findByOrganizationIdAndId("default", 2L))
                .thenReturn(Optional.of(enabledOidcEntity(2L, "Acme Okta", List.of("old.example"), "acme-okta")));
        when(routeRepository.findBySsoConnectionId(1L)).thenReturn(
                List.of(routeRow(1L, "acme.example", "acme-entra").toBuilder().succeededDomain("old.example").build()));
        when(repository.save(any())).thenReturn(entity);

        // when
        sut.updateDetails(1L, new UpdateConnectionDetailsRequest("Acme Entra", List.of("acme.example")));

        // then
        assertThat(rerouteSpecOf().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("acme.example", "acme-entra", "old.example"));
    }

    /**
     * A full save composes the provider from the configuration it was handed, so it would drop a declared window unless
     * the declaration travels with it too. The console reaches this path whenever an administrator re-enters the
     * connection's credentials, which is an ordinary thing to do in the middle of a migration.
     */
    @Test
    void update_carriesTheSuccessionTheRowDeclares() {

        // given
        var entity = succeedingEntity();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.findByOrganizationIdAndId("default", 2L))
                .thenReturn(Optional.of(enabledOidcEntity(2L, "Acme Okta", List.of("old.example"), "acme-okta")));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        sut.update(1L, oidcUpdateRequest("Acme Entra", List.of("acme.example")));

        // then
        assertThat(lastBrokerSpec().succeedsBaseAlias()).isEqualTo("acme-okta");
        assertThat(lastBrokerSpec().successionUntil()).isEqualTo(WINDOW_END);
    }

    /**
     * Health is what catches a provider whose keys stopped saying what the row says, in either direction, so the check
     * has to be told what the row says. A check that left this out would report a provider still carrying a closed
     * window as healthy.
     */
    @Test
    void verify_assertsTheSuccessionTheRowDeclares() {

        // given
        var entity = succeedingEntity();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.findByOrganizationIdAndId("default", 2L))
                .thenReturn(Optional.of(enabledOidcEntity(2L, "Acme Okta", List.of("old.example"), "acme-okta")));
        when(identityBrokerAdmin.verifyConnection(any())).thenReturn(IdentityBrokerAdmin.ConnectionCheck.ok());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        sut.verify(1L);

        // then
        var checked = ArgumentCaptor.forClass(IdentityBrokerAdmin.ConnectionCheckSpec.class);
        verify(identityBrokerAdmin).verifyConnection(checked.capture());
        assertThat(checked.getValue().succeedsBaseAlias()).isEqualTo("acme-okta");
        assertThat(checked.getValue().successionUntil()).isEqualTo(WINDOW_END);
    }

    /**
     * The window travels to the console on the connection it belongs to, rather than on a route of its own, because it
     * is a fact about that connection and the console reads it beside the domains it rewrites.
     */
    @Test
    void one_carriesTheSuccessionTheConsoleReads() {

        // given
        var entity = succeedingEntity();
        var view = ConnectionSuccession.builder().predecessorConnectionId(2L).predecessorDisplayName("Acme Okta")
                .closesAt(WINDOW_END).open(true).matchedCount(412L).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(successions.successionOf(entity)).thenReturn(view);

        // when
        var actual = sut.one(1L);

        // then
        assertThat(actual.succession()).isSameAs(view);
    }

    @Test
    void updateDetails_notFound_throwsNotFoundException() {

        // given
        when(repository.findByOrganizationIdAndId("default", 99L)).thenReturn(Optional.empty());

        // when/then
        var request = new UpdateConnectionDetailsRequest("Acme", List.of());
        assertThatThrownBy(() -> sut.updateDetails(99L, request)).isInstanceOf(NotFoundException.class);
    }

    /**
     * The same legacy bare alias in two Organizations. Both owners pass every ownership check the broker adapter can
     * make, because both really do own a row carrying the alias, so without this refusal the second one's update is PUT
     * straight over the first one's identity provider.
     */
    @Test
    void update_aliasAnotherOrganizationAlsoHolds_isRefusedBeforeAnythingIsWritten() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        doThrow(new ConflictException("SSO_ALIAS_SHARED", "alias 'okta' is claimed by more than one Organization"))
                .when(duplicateAliasGuard).requireSoleHolder("okta");

        var request = new UpdateSsoConnectionRequest("Acme Okta Updated", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null),
                        null));

        // when/then
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_ALIAS_SHARED");
        verify(repository, never()).save(any());
        verify(identityBrokerAdmin, never()).upsertConnection(any());
    }

    @Test
    void create_tenantAlreadyClaimed_throwsConflictExceptionNotARawIntegrityViolation() {

        // given - the partial unique index on aad_tenant_id fires when a second Organization claims the same tenant
        var request = entraOidcRequest(TENANT);
        when(repository.save(any())).thenThrow(new IllegalStateException("could not save", new DuplicateKeyException(
                "duplicate key value violates unique constraint " + "\"uq_sso_connection_aad_tenant_id\"")));

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_TENANT_ALREADY_CLAIMED").hasMessageContaining(TENANT);
    }

    @Test
    void create_unrelatedIntegrityViolation_isNotMistakenForATenantConflict() {

        // given
        var request = entraOidcRequest(TENANT);
        when(repository.save(any())).thenThrow(new DuplicateKeyException("violates unique constraint \"some_other\""));

        // when/then
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void update_tenantAlreadyClaimed_throwsConflictException() {

        // given
        var entity = enabledOidcEntity(1L, "Acme", List.of("acme.example"), "acme");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenThrow(new DuplicateKeyException(
                "duplicate key value violates unique constraint \"uq_sso_connection_aad_tenant_id\""));

        var request = entraUpdateRequest("Acme", IdpProvider.ENTRA, TENANT);

        // when/then
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_TENANT_ALREADY_CLAIMED");
    }

    @Test
    void create_tenantClaimedByAnEnabledRowOnlyOnTheEnabledFlip_throwsConflictAndRemovesTheOrphanBroker() {

        // given - the DRAFT insert succeeds (drafts are excluded from the index by V12); the ENABLED flip trips it
        var request = entraOidcRequest(TENANT);
        var draft = SsoConnectionRecord.builder().id(50L).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName("Acme Entra").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("default-acme-entra").provider(IdpProvider.ENTRA).aadTenantId(TENANT).build();
        when(repository.save(any())).thenReturn(draft).thenThrow(new DuplicateKeyException(
                "duplicate key value violates unique constraint \"uq_sso_connection_aad_tenant_id\""));

        // when/then - a clean 409, and the broker IdP created before the failing flip is removed (no orphan)
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_TENANT_ALREADY_CLAIMED");
        var alias = lastBrokerSpec().baseAlias();
        verify(identityBrokerAdmin).removeConnection("default", List.of(alias));
    }

    @Test
    void create_unrelatedFailureOnTheEnabledFlip_propagatesUntranslatedAndLeavesTheBrokerAlone() {

        // given - the ENABLED flip fails for a reason that is not the tenant-uniqueness violation
        var request = entraOidcRequest(TENANT);
        var draft = SsoConnectionRecord.builder().id(51L).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName("Acme Entra").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("default-acme-entra").provider(IdpProvider.ENTRA).aadTenantId(TENANT).build();
        when(repository.save(any())).thenReturn(draft).thenThrow(new IllegalStateException("connection reset"));

        // when/then - it is not a tenant conflict, so it is rethrown as-is and the broker cleanup does not run
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(IllegalStateException.class);
        verify(identityBrokerAdmin, never()).removeConnection(any(), any());
    }

    @Test
    void create_tenantConflictWhenTheBrokerCleanupItselfFails_stillSurfacesTheConflict() {

        // given - the ENABLED flip is a tenant conflict, but removing the orphan broker connection also fails
        var request = entraOidcRequest(TENANT);
        var draft = SsoConnectionRecord.builder().id(52L).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName("Acme Entra").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("default-acme-entra").provider(IdpProvider.ENTRA).aadTenantId(TENANT).build();
        when(repository.save(any())).thenReturn(draft).thenThrow(new DuplicateKeyException(
                "duplicate key value violates unique constraint \"uq_sso_connection_aad_tenant_id\""));
        doThrow(new IllegalStateException("broker unreachable")).when(identityBrokerAdmin).removeConnection("default",
                List.of("default-acme-entra"));

        // when/then - the cleanup failure is swallowed; the caller still gets the 409, never masked by the cleanup
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_TENANT_ALREADY_CLAIMED");
    }

    /**
     * The one {@code removeConnection} neither of the succession guards can reach, because a save changing no domain
     * still gets here. On an update the alias already existed before the request began, so this cleanup is not undoing
     * a create: it deletes the customer's live identity provider and every {@code federated_identity} row on it - the
     * evidence the succession matches against - while the database rolls back and Keycloak does not. The orphan is left
     * standing instead, which diverges no further than the deletion would and destroys nothing.
     *
     * <p>
     * The port is still called, with nothing to remove: an empty list is a documented no-op that costs no admin-API
     * call, and asserting the empty argument rather than an absent call is what pins that the decision was made and
     * came back with none, rather than that the cleanup happened to be skipped for some other reason.
     */
    @Test
    void update_tenantConflictOnAPredecessorUnderAnOpenSuccession_leavesTheProviderStanding() {

        // given
        var entity = enabledOidcEntity(1L, "Acme", List.of("acme.example"), "acme").toBuilder()
                .provider(IdpProvider.ENTRA).aadTenantId(TENANT).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0)).thenThrow(new DuplicateKeyException(
                "duplicate key value violates unique constraint \"uq_sso_connection_aad_tenant_id\""));
        when(successions.aliasesSafeToDestroy(any(), any())).thenReturn(List.of());

        // when/then
        var request = entraUpdateRequest("Acme", IdpProvider.ENTRA, TENANT);
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_TENANT_ALREADY_CLAIMED");
        verify(identityBrokerAdmin).removeConnection("default", List.of());
    }

    /**
     * <strong>Which aliases may be destroyed is asked before the save, not after it fails.</strong> The exception the
     * compensation catches is a real Postgres 23505 on {@code uq_sso_connection_aad_tenant_id}, so the transaction is
     * aborted by the time the catch block runs and Postgres refuses every further statement on it with {@code 25P02}. A
     * read issued there would throw, the best-effort catch would swallow it, and the identity provider would silently
     * never be removed - on every tenant-conflict path, not only a succession one.
     *
     * <p>
     * Ordering is the whole of the fix, so ordering is what this pins. It is asserted in this suite rather than only
     * reasoned about, because a mock answers a read on an aborted transaction perfectly happily: no Mockito drive can
     * fail the way production would. {@code SsoConnectionRepositoryTest} pins the database half of the same fact.
     */
    @Test
    void update_asksWhichAliasesAreDestroyableBeforeTheSaveThatMayAbortTheTransaction() {

        // given
        var entity = enabledOidcEntity(1L, "Acme", List.of("acme.example"), "acme").toBuilder()
                .provider(IdpProvider.ENTRA).aadTenantId(TENANT).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0)).thenThrow(new DuplicateKeyException(
                "duplicate key value violates unique constraint \"uq_sso_connection_aad_tenant_id\""));

        // when
        var request = entraUpdateRequest("Acme", IdpProvider.ENTRA, TENANT);
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ConflictException.class);

        // then - the question, then the ENABLED-flip save that fails, then the cleanup acting on the answer already in
        // hand. The DRAFT save has gone by before the question is asked, which is why only one save is named here.
        var order = inOrder(successions, repository, identityBrokerAdmin);
        order.verify(successions).aliasesSafeToDestroy(any(), eq(List.of("acme")));
        order.verify(repository).save(any());
        order.verify(identityBrokerAdmin).removeConnection("default", List.of("acme"));
        verify(repository, times(2)).save(any());
    }

    /**
     * A save that could not fail that way asks nothing. {@code uq_sso_connection_aad_tenant_id} is partial on a
     * non-null {@code aad_tenant_id}, and {@code tenantConflictOrNull} matches that index and nothing else, so a
     * connection claiming no Entra tenant can never reach the compensation - and preparing for it would cost an indexed
     * read on every non-Entra write in the module and log a warning on requests that succeed.
     */
    @Test
    void create_withoutAnEntraTenant_neverAsksWhichAliasesAreDestroyable() {

        // given
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec"));

        // then
        verify(successions).aliasesSafeToDestroy(any(), eq(List.of()));
    }

    // ── directory group keys follow the provider (I-2) ────────────────────────

    @Test
    void create_entra_rekeysDirectoryGroupsToExternalId() {

        // given - groups SCIM-provisioned before this connection existed carry display-name keys
        var request = entraOidcRequest(TENANT);
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(request);

        // then
        verify(rekeyer).rekeyTo("default", IdpProvider.ENTRA);
    }

    @Test
    void create_nonEntra_rekeysDirectoryGroupsToDisplayName() {

        // given
        var request = oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec");
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(request);

        // then
        verify(rekeyer).rekeyTo("default", IdpProvider.GENERIC_OIDC);
    }

    @Test
    void update_rekeysDirectoryGroupsToTheEffectiveProvider() {

        // given - the update body omits provider, so the stored ENTRA pairing is the effective one
        var entity = entraEntity(TENANT);
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        var request = entraUpdateRequest("Acme Entra", null, null);

        // when
        sut.update(1L, request);

        // then
        verify(rekeyer).rekeyTo("default", IdpProvider.ENTRA);
    }

    // ── update carries provider and tenant (I-4) ──────────────────────────────

    @Test
    void update_absentProviderAndTenant_leavesStoredValuesUnchanged() {

        // given - the shipped frontend posts an update body carrying neither field
        var entity = entraEntity(TENANT);
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        var request = entraUpdateRequest("Acme Entra Renamed", null, null);

        // when
        var actual = sut.update(1L, request);

        // then
        assertThat(actual.provider()).isEqualTo(IdpProvider.ENTRA);
        assertThat(actual.aadTenantId()).isEqualTo(TENANT);
        assertThat(actual.displayName()).isEqualTo("Acme Entra Renamed");
    }

    /**
     * The V9 backfill can leave {@code provider=ENTRA} with a null tenant, and such a row used to be updatable by
     * naming its own issuer. It no longer is on OIDC, and that is the point rather than a regression: there is nothing
     * to derive a sign-in address from, and the alternative would be to record one the caller chose, on a row claiming
     * to federate a Microsoft directory. The remedy costs the one field the row is actually missing, which is what
     * {@link #update_suppliedTenant_repairsAnEntraRowStuckWithoutOne} does.
     */
    @Test
    void update_absentTenantOnEntraRowWithNullTenant_asksForTheDirectoryIdRatherThanAnIssuer() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Entra", List.of("acme.example"), "acme-entra").toBuilder()
                .provider(IdpProvider.ENTRA).aadTenantId(null).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        var request = entraUpdateRequest("Acme Entra", null, null);

        // when/then
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining("aadTenantId");
        verify(repository, never()).save(any());
    }

    @Test
    void update_suppliedTenant_repairsAnEntraRowStuckWithoutOne() {

        // given - the remedy path: the row was backfilled to ENTRA with no tenant and group discovery silently no-ops
        var entity = enabledOidcEntity(1L, "Acme Entra", List.of("acme.example"), "acme-entra").toBuilder()
                .provider(IdpProvider.ENTRA).aadTenantId(null).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        var request = entraUpdateRequest("Acme Entra", null, TENANT);

        // when
        var actual = sut.update(1L, request);

        // then
        assertThat(actual.provider()).isEqualTo(IdpProvider.ENTRA);
        assertThat(actual.aadTenantId()).isEqualTo(TENANT);
    }

    @Test
    void update_suppliedProviderPromotesANonEntraRowToEntra() {

        // given
        var entity = enabledOidcEntity(1L, "Acme", List.of("acme.example"), "acme");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        var request = entraUpdateRequest("Acme", IdpProvider.ENTRA, TENANT);

        // when
        var actual = sut.update(1L, request);

        // then
        assertThat(actual.provider()).isEqualTo(IdpProvider.ENTRA);
        assertThat(actual.aadTenantId()).isEqualTo(TENANT);
    }

    /**
     * A tenant and an issuer that named different directories used to be the way a repointed row went wrong, and it was
     * refused. The pair can no longer disagree: repointing the row at another directory moves the sign-in address with
     * it, in the same write, because one is built from the other.
     */
    @Test
    void update_suppliedTenant_carriesTheIssuerToTheNewDirectory() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Entra", List.of("acme.example"), "acme-entra").toBuilder()
                .provider(IdpProvider.ENTRA).aadTenantId(TENANT).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        var request = entraUpdateRequest("Acme Entra", null, "99999999-9999-9999-9999-999999999999");
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        // when
        var actual = sut.update(1L, request);

        // then - the new tenant and the address the row now logs in through are the same statement
        assertThat(actual.aadTenantId()).isEqualTo("99999999-9999-9999-9999-999999999999");
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getOidcIssuer)
                .containsOnly("https://login.microsoftonline.com/99999999-9999-9999-9999-999999999999/v2.0");
    }

    @Test
    void update_suppliedEntraProviderWithoutTenant_throwsValidationException() {

        // given
        var entity = enabledOidcEntity(1L, "Acme", List.of("acme.example"), "acme");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        var request = new UpdateSsoConnectionRequest("Acme", List.of("acme.example"), IdpProvider.ENTRA, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null),
                        null));

        // when/then
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining("aadTenantId");
    }

    // ── the binding is revalidated on every update of an ENTRA row (C-1) ──────

    /**
     * The drift the every-update re-check exists to stop, now closed one step earlier. A body carrying neither provider
     * nor tenant used to keep the stored tenant while rewriting the login target, and only the host allowlist stopped
     * it landing on a host the attacker controls. An ENTRA row's login target is no longer something a body can rewrite
     * at all.
     */
    @Test
    void update_entraRowRepointedByIssuerAlone_throwsValidationException() {

        // given
        var entity = entraEntity(TENANT);
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        var request = new UpdateSsoConnectionRequest("Acme Entra", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://attacker.example/" + TENANT + "/v2.0",
                        "cid", "sec", null), null));

        // when/then
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining("issuer");
        verify(identityBrokerAdmin, never()).upsertConnection(any());
        verify(repository, never()).save(any());
    }

    /** Refused for the same reason even when the issuer supplied is a genuine Microsoft one, for another tenant. */
    @Test
    void update_entraRowRepointedByIssuerAloneAtAnotherTenant_throwsValidationException() {

        // given
        var entity = entraEntity(TENANT);
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        var request = new UpdateSsoConnectionRequest("Acme Entra", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig(boundIssuer(VICTIM_TENANT), "cid", "sec", null),
                        null));

        // when/then
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH");
        verify(repository, never()).save(any());
    }

    @Test
    void update_demotionToANonEntraProvider_clearsTheStoredTenant() {

        // given - the row stops federating the tenant, so it must stop holding the global unique-index slot
        var entity = entraEntity(TENANT);
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        var request = new UpdateSsoConnectionRequest("Acme", List.of("acme.example"), IdpProvider.GENERIC_OIDC, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null),
                        null));

        // when
        var actual = sut.update(1L, request);

        // then
        assertThat(actual.provider()).isEqualTo(IdpProvider.GENERIC_OIDC);
        assertThat(actual.aadTenantId()).isNull();
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getAadTenantId).containsOnlyNulls();
    }

    /**
     * The console decides what to tell an administrator from this value: an OIDC connection with no stamp is waiting
     * for a first sign-in, a SAML one is waiting for nothing. Dropping it in the mapper would leave both of them
     * reading as a failed consent check, which is the state this field exists to stop the page inventing.
     */
    @Test
    void list_carriesWhetherTheDirectoryHasBeenProved() {

        // given
        var provedAt = Instant.parse("2026-08-27T10:15:30Z");
        when(repository.findByOrganizationId("default"))
                .thenReturn(List.of(entraEntity(TENANT).toBuilder().tenantProvedAt(provedAt).build(),
                        entraEntity(TENANT).toBuilder().id(2L).keycloakIdpAlias("acme-entra-2").build()));

        // when
        var actual = sut.list();

        // then
        assertThat(actual.get(0).tenantProvedAt()).isEqualTo(provedAt);
        assertThat(actual.get(1).tenantProvedAt()).isNull();
    }

    // ── a proof belongs to one directory ──────────────────────────────

    /**
     * The one route that would otherwise turn a legitimate proof into the original exploit: prove ownership of the
     * Organization's own directory, then repoint the connection - issuer and tenant together, so every shape check
     * still passes - at somebody else's and keep reading with the stamp already banked.
     */
    @Test
    void update_repointedAtAnotherTenant_dropsTheProofItHadForTheOldOne() {

        // given - a connection already proved against its own directory
        var entity = entraEntity(TENANT).toBuilder().tenantProvedAt(Instant.parse("2026-08-27T10:15:30Z")).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        var request = entraUpdateRequest("Acme Entra", IdpProvider.ENTRA, VICTIM_TENANT);

        // when
        sut.update(1L, request);

        // then - every write of the row carries the victim's tenant and no proof at all
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getAadTenantId).containsOnly(VICTIM_TENANT);
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getTenantProvedAt).containsOnlyNulls();
    }

    /**
     * The same repoint one table over. A domain proved through this connection's directory rests on the stamp that has
     * just been cleared, so it has to fall with it; what actually happens to those rows is
     * {@code EmailDomainClaimsTest.aClearedTenantStampTakesEveryDomainItVouchedForWithIt}.
     *
     * <p>
     * The order is the assertion, not an incidental detail. {@link ConnectionRouting#planForUpdate} reads the verified
     * set to decide what this write routes, so revoking first is what stops the repointed connection routing those
     * domains in this same transaction rather than one edit later.
     */
    @Test
    void update_repointedAtAnotherTenant_revokesEveryDomainItVouchedForBeforeRoutingIsPlanned() {

        // given
        var entity = entraEntity(TENANT).toBuilder().tenantProvedAt(Instant.parse("2026-08-27T10:15:30Z")).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        var request = entraUpdateRequest("Acme Entra", IdpProvider.ENTRA, VICTIM_TENANT);

        // when
        sut.update(1L, request);

        // then
        var order = inOrder(emailDomainClaims);
        order.verify(emailDomainClaims).revokeVouchedBy("default", 1L);
        order.verify(emailDomainClaims, atLeastOnce()).provedDomainsOf("default");
    }

    /** The SAML-draft branch clears the stamp too, and a draft is one metadata field away from being brokered. */
    @Test
    void update_samlDraftRepointed_alsoRevokesEveryDomainItVouchedFor() {

        // given
        var entity = SsoConnectionRecord.builder().id(7L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-saml").provider(IdpProvider.ENTRA).aadTenantId(TENANT)
                .tenantProvedAt(Instant.parse("2026-08-27T10:15:30Z")).build();
        when(repository.findByOrganizationIdAndId("default", 7L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        var request = new UpdateSsoConnectionRequest("Acme SAML", List.of("acme.example"), IdpProvider.ENTRA,
                VICTIM_TENANT, new SsoProviderConfig(null, null));

        // when
        sut.update(7L, request);

        // then
        verify(emailDomainClaims).revokeVouchedBy("default", 7L);
    }

    /**
     * Renaming a connection must not cost a customer the domains their directory already vouched for, exactly as it
     * must not cost them the stamp itself.
     */
    @Test
    void update_leavingTheTenantAlone_revokesNothing() {

        // given
        var entity = entraEntity(TENANT).toBuilder().tenantProvedAt(Instant.parse("2026-08-27T10:15:30Z")).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        var request = entraUpdateRequest("Acme Entra Renamed", null, null);

        // when
        sut.update(1L, request);

        // then
        verify(emailDomainClaims, never()).revokeVouchedBy(any(), any());
    }

    /**
     * Deleting the connection removes its tenant stamp as surely as repointing it does, so the rule binds this path
     * too. {@code vouched_by_connection_id} carries no foreign key deliberately - {@code SET NULL} would leave the
     * domain verified with no voucher at all, which is the laundering, and {@code CASCADE} would destroy the
     * Organization's claim on the domain outright - so nothing but this call contains it.
     */
    @Test
    void delete_revokesEveryDomainTheConnectionVouchedFor() {

        // given
        var entity = entraEntity(TENANT).toBuilder().tenantProvedAt(Instant.parse("2026-08-27T10:15:30Z")).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        // when
        sut.delete(1L);

        // then
        verify(emailDomainClaims).revokeVouchedBy("default", 1L);
    }

    /** A delete refused because two Organizations hold the alias must leave the claim table exactly as it was. */
    @Test
    void delete_refusedForASharedAlias_revokesNothing() {

        // given
        var entity = enabledOidcEntity(1L, "Acme", List.of("acme.example"), "okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        doThrow(new ConflictException("SSO_ALIAS_SHARED", "alias 'okta' is claimed by more than one Organization"))
                .when(duplicateAliasGuard).requireSoleHolder("okta");

        // when/then
        assertThatThrownBy(() -> sut.delete(1L)).isInstanceOf(ConflictException.class);
        verify(emailDomainClaims, never()).revokeVouchedBy(any(), any());
    }

    @Test
    void update_leavingTheTenantAlone_keepsTheProof() {

        // given - the shipped frontend posts an update body carrying neither provider nor tenant
        var provedAt = Instant.parse("2026-08-27T10:15:30Z");
        var entity = entraEntity(TENANT).toBuilder().tenantProvedAt(provedAt).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        var request = entraUpdateRequest("Acme Entra Renamed", null, null);

        // when
        sut.update(1L, request);

        // then - renaming a connection must not cost a customer their directory access
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getTenantProvedAt).containsOnly(provedAt);
    }

    @Test
    void update_samlDraftKeptWithoutMetadataAndRepointed_alsoDropsTheProof() {

        // given - the draft branch writes the row too, and a draft carrying a stale proof would be read the moment it
        // was activated
        var entity = SsoConnectionRecord.builder().id(7L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-saml").provider(IdpProvider.ENTRA).aadTenantId(TENANT)
                .tenantProvedAt(Instant.parse("2026-08-27T10:15:30Z")).build();
        when(repository.findByOrganizationIdAndId("default", 7L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        var request = new UpdateSsoConnectionRequest("Acme SAML", List.of("acme.example"), IdpProvider.ENTRA,
                VICTIM_TENANT, new SsoProviderConfig(null, null));

        // when
        sut.update(7L, request);

        // then
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getAadTenantId()).isEqualTo(VICTIM_TENANT);
        assertThat(captor.getValue().getTenantProvedAt()).isNull();
    }

    @Test
    void update_samlDraftStillWithoutMetadata_staysDraftAndSkipsBroker() {

        // given - editing a draft's name before Entra is configured must not try to broker it
        var entity = SsoConnectionRecord.builder().id(7L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-saml").provider(IdpProvider.ENTRA).aadTenantId(TENANT).build();
        when(repository.findByOrganizationIdAndId("default", 7L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        var request = new UpdateSsoConnectionRequest("Acme SAML Renamed", List.of("acme.example"), null, null,
                new SsoProviderConfig(null, ""));

        // when
        var actual = sut.update(7L, request);

        // then - still a draft, tenant preserved, broker untouched
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.DRAFT);
        assertThat(actual.displayName()).isEqualTo("Acme SAML Renamed");
        assertThat(actual.aadTenantId()).isEqualTo(TENANT);
        verify(identityBrokerAdmin, never()).upsertConnection(any());
    }

    @Test
    void update_samlDraftGainsMetadata_brokersAndFlipsToEnabled() {

        // given - the admin pastes the metadata Entra produced; the tenant now binds against it
        var entity = SsoConnectionRecord.builder().id(8L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme Entra").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("default-acme-entra").provider(IdpProvider.ENTRA).aadTenantId(TENANT).build();
        when(repository.findByOrganizationIdAndId("default", 8L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        var request = new UpdateSsoConnectionRequest("Acme Entra", List.of("acme.example"), IdpProvider.ENTRA, TENANT,
                new SsoProviderConfig(null, entraSamlMetadata(TENANT)));

        // when
        var actual = sut.update(8L, request);

        // then - activation path ran: broker called, re-key called, status ENABLED
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.ENABLED);
        var captor = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(captor.capture());
        verify(rekeyer).rekeyTo("default", IdpProvider.ENTRA);

        // update's alias came from requireOwned - a database row this Organization already owns - so the broker
        // call must name it as owned, or a foreign-alias collision would be refused instead of upserted
        assertThat(captor.getValue().ownedAliases()).containsExactly("default-acme-entra");
    }

    @Test
    void create_samlProtocol_callsBrokerWithSamlConfig() {

        // given
        var samlXml = """
                <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                      <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                    <SingleSignOnService
                        Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST" Location="https://idp.acme/saml/sso"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""";
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"), null, null,
                new SsoProviderConfig(null, samlXml));
        var draft = SsoConnectionRecord.builder().id(20L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-saml").build();
        var enabled = draft.toBuilder().status(SsoConnectionStatus.ENABLED).build();
        when(repository.save(any())).thenReturn(draft).thenReturn(enabled);

        // when
        var result = sut.create(request);

        // then - SAML branch of buildProviderConfig executed; broker received a SAML spec
        var captor = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(captor.capture());
        assertThat(result.protocol()).isEqualTo(SsoProtocol.SAML);

        // every key Keycloak defaults to something wrong for brokering must be stated explicitly
        assertThat(captor.getValue().providerConfig())
                .containsEntry("singleSignOnServiceUrl", "https://idp.acme/saml/sso")
                .containsEntry("signingCertificate", "MIIBcert").containsEntry("postBindingResponse", "true")
                .containsEntry("postBindingAuthnRequest", "true").containsEntry("validateSignature", "true")
                .containsEntry("wantAssertionsSigned", "true").containsEntry("principalType", "SUBJECT");

        // create's alias was just generated: no row of ours claims it yet, so the broker call must claim ownership
        // of nothing at all - an alias that already exists in the realm is refused, never overwritten
        assertThat(captor.getValue().ownedAliases()).isEmpty();
    }

    @Test
    void create_samlProtocol_putsTheCustomersEntityIdInIdpEntityIdAndNeverInEntityId() {

        // given - "entityId" is axonia's OWN SP entity id, which only the adapter can know. Feeding the customer's
        // entity id into it made Keycloak introduce itself to Entra as Entra, rejected with AADSTS700016.
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"), null, null,
                new SsoProviderConfig(null, samlMetadataXml()));
        stubDraftThenEnabled(SsoProtocol.SAML, "acme-saml");

        // when
        sut.create(request);

        // then
        var captor = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(captor.capture());
        assertThat(captor.getValue().providerConfig()).containsEntry("idpEntityId", "https://idp.acme/sso")
                .doesNotContainKey("entityId");
    }

    @Test
    void create_samlProtocol_usesTheSaml11EmailNameIdFormatThatEntraAccepts() {

        // given - Entra accepts exactly four NameID policy formats and the SAML 2.0 emailAddress URN is not one of
        // them. This test exists to fail loudly if anyone "corrects" the 1.1 URN to 2.0 for symmetry.
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"), null, null,
                new SsoProviderConfig(null, samlMetadataXml()));
        stubDraftThenEnabled(SsoProtocol.SAML, "acme-saml");

        // when
        sut.create(request);

        // then
        var captor = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(captor.capture());
        assertThat(captor.getValue().providerConfig()).containsEntry("nameIDPolicyFormat",
                "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress");
    }

    // ── the metadata descriptor URL ───────────────────────────────────────────

    private static final String APPLICATION = "88888888-8888-8888-8888-888888888888";

    private static String entraMetadataUrl(String tenant) {

        return "https://login.microsoftonline.com/" + tenant
                + "/federationmetadata/2007-06/federationmetadata.xml?appid=" + APPLICATION;
    }

    private SsoConnectionRecord firstSavedRow() {

        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);
        verify(repository, atLeastOnce()).save(captor.capture());
        return captor.getAllValues().getFirst();
    }

    private SsoConnectionRecord lastSavedRow() {

        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);
        verify(repository, atLeastOnce()).save(captor.capture());
        return captor.getAllValues().getLast();
    }

    /**
     * The whole point of the descriptor URL: Keycloak is handed the address and keeps the validating certificates
     * current itself, so nothing here ever rewrites a certificate.
     */
    @Test
    void create_genericSamlWithADescriptorUrl_storesTheUrlAndHandsItToKeycloak() {

        // given
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata"))
                .thenReturn(Optional.of(samlMetadataXml()));
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                IdpProvider.GENERIC_SAML, null, new SsoProviderConfig(null, null, "https://idp.acme/metadata", null));
        stubDraftThenEnabled(SsoProtocol.SAML, "acme-saml");

        // when
        sut.create(request);

        // then - Keycloak fetches its own certificates, and is told so instead of being handed a stale one
        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(spec.capture());
        assertThat(spec.getValue().providerConfig()).containsEntry("metadataDescriptorUrl", "https://idp.acme/metadata")
                .containsEntry("useMetadataDescriptorUrl", "true").doesNotContainKey("signingCertificate");
    }

    /**
     * The row keeps the address so the sweep can ask it again, and records that it answered - from the injected clock,
     * never from SQL {@code now()}.
     */
    @Test
    void create_aDescriptorUrlThatAnswered_isStampedReachableAndConfirmed() {

        // given
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata"))
                .thenReturn(Optional.of(samlMetadataXml()));
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                IdpProvider.GENERIC_SAML, null, new SsoProviderConfig(null, null, "https://idp.acme/metadata", null));
        stubDraftThenEnabled(SsoProtocol.SAML, "acme-saml");

        // when
        sut.create(request);

        // then
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(firstSavedRow().getMetadataReachable()).isTrue();
        assertThat(firstSavedRow().getMetadataCheckedAt()).isEqualTo(CLOCK.instant());
        assertThat(firstSavedRow().getMetadataConfirmedAt()).isEqualTo(CLOCK.instant());
    }

    @Test
    void create_aDescriptorUrlThatAnswered_recordsTheDescriptorUrlAsTheTrustRoot() {

        // given
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata"))
                .thenReturn(Optional.of(samlMetadataXml()));
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                IdpProvider.GENERIC_SAML, null, new SsoProviderConfig(null, null, "https://idp.acme/metadata", null));
        stubDraftThenEnabled(SsoProtocol.SAML, "acme-saml");

        // when
        sut.create(request);

        // then
        assertThat(firstSavedRow().getSamlTrustRoot()).isEqualTo(SamlTrustRoot.DESCRIPTOR_URL);
    }

    @Test
    void create_aPastedDocument_recordsThePastedCertificateAsTheTrustRoot() {

        // given
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                IdpProvider.GENERIC_SAML, null, new SsoProviderConfig(null, samlMetadataXml()));
        stubDraftThenEnabled(SsoProtocol.SAML, "acme-saml");

        // when
        sut.create(request);

        // then
        assertThat(firstSavedRow().getSamlTrustRoot()).isEqualTo(SamlTrustRoot.PASTED_CERTIFICATE);
    }

    /** Keycloak has never been told about a DRAFT, so it rests on nothing. */
    @Test
    void create_aSamlDraft_recordsNoTrustRoot() {

        // given
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.empty());
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                IdpProvider.GENERIC_SAML, null, new SsoProviderConfig(null, null, "https://idp.acme/metadata", null));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(request);

        // then
        assertThat(firstSavedRow().getSamlTrustRoot()).isNull();
    }

    @Test
    void create_anOidcConnection_recordsNoTrustRoot() {

        // given
        var request = oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec");
        stubDraftThenEnabled(SsoProtocol.OIDC, "acme-okta");

        // when
        sut.create(request);

        // then
        assertThat(firstSavedRow().getSamlTrustRoot()).isNull();
    }

    /**
     * A configuration write must never fail because somebody else's server was down, which is the rule V89 already
     * states for {@code issuer_reachable}. With no entity id and no sign-on destination the connection cannot be
     * brokered, so it is saved as a draft carrying its URL.
     *
     * <p>
     * The verdict is recorded rather than left null, because this path <em>did</em> ask. Null on that column means
     * never asked; asked and got nothing is {@code false}, and confusing the two is exactly what
     * {@link SsoConnectionRecord} keeps the distinction for.
     */
    @Test
    void create_aDescriptorUrlThatAnsweredNothing_savesADraftCarryingTheUrlAndAFalseVerdict() {

        // given
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                IdpProvider.GENERIC_SAML, null, new SsoProviderConfig(null, null, "https://idp.acme/metadata", null));

        // when
        var actual = sut.create(request);

        // then
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.DRAFT);
        verify(identityBrokerAdmin, never()).upsertConnection(any());
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(firstSavedRow().getMetadataReachable()).isFalse();
        assertThat(firstSavedRow().getMetadataCheckedAt()).isEqualTo(CLOCK.instant());
        assertThat(firstSavedRow().getMetadataConfirmedAt()).isNull();
    }

    /**
     * A pasted document alongside a URL that answers nothing must leave Keycloak validating against the certificates
     * the paste carries. Telling it to fetch an address axonia never reached would discard working certificates for one
     * nothing has ever contacted, and the connection would verify healthy while signing nobody in.
     *
     * <p>
     * "Answers nothing" includes a 200 serving something that is not metadata - an HTML error page, a proxy
     * interstitial, a captive-portal login - because {@link SamlMetadataSource#fetchUsableDocument} parses before it
     * answers. That is the case this stub stands for, and it is the one that would otherwise fail every save of a
     * working connection, a rename included. The parse itself is proven in {@code SamlMetadataSourceTest}, on the far
     * side of the port.
     */
    @Test
    void create_aPasteWithADescriptorUrlServingNoUsableMetadata_keepsTheCertificatesAndBrokersNormally() {

        // given - the ordinary Entra shape once an application id exists: a parseable document and a derived URL
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.empty());
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                IdpProvider.GENERIC_SAML, null,
                new SsoProviderConfig(null, samlMetadataXml(), "https://idp.acme/metadata", null));
        stubDraftThenEnabled(SsoProtocol.SAML, "acme-saml");

        // when
        sut.create(request);

        // then - brokered on the certificates it holds, and never pointed at the address that did not answer
        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(spec.capture());
        assertThat(spec.getValue().providerConfig()).containsEntry("signingCertificate", "MIIBcert")
                .doesNotContainKey("useMetadataDescriptorUrl").doesNotContainKey("metadataDescriptorUrl");

        // and the row still records the address and what asking it found, so the sweep can ask again
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(firstSavedRow().getMetadataReachable()).isFalse();
    }

    /**
     * The console restates the descriptor URL on no body it ever sends: {@code ConnectHandback} posts
     * {@code providerConfig: { samlMetadataXml }} and nothing else, so without the stored fallback in
     * {@link SamlMetadataUrlSource} every pasted document would take the URL and all three freshness columns with it,
     * silently ending the rotation the connection was doing.
     */
    @Test
    void update_aPasteThatDoesNotRestateTheDescriptorUrl_keepsTheUrlRatherThanWipingIt() {

        // given - the exact body the console sends, over a connection resting on a descriptor URL
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata"))
                .thenReturn(Optional.of(samlMetadataXml()));
        when(repository.findByOrganizationIdAndId("default", 11L))
                .thenReturn(Optional.of(descriptorConnection(Instant.parse("2026-09-01T00:00:00Z"))));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme SAML", List.of("acme.example"), IdpProvider.GENERIC_SAML,
                null, new SsoProviderConfig(null, samlMetadataXml()));

        // when
        sut.update(11L, request);

        // then
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(spec.capture());
        assertThat(spec.getValue().providerConfig()).containsEntry("metadataDescriptorUrl", "https://idp.acme/metadata")
                .containsEntry("useMetadataDescriptorUrl", "true");
    }

    /**
     * The other end of the same rule, on the branch that clears rather than the one that keeps. A connection can still
     * stop naming any address at all: switched to a Microsoft directory with no application id to build one from and
     * nothing supplied, the derived URL is null, and the three freshness columns go with it.
     *
     * <p>
     * A row asserting its metadata was confirmed against an address it no longer holds is the same lie the cleared
     * {@code samlSsoUrl} exists to stop telling. Without this the clearing branch has no assertion on it anywhere:
     * keeping the three columns instead of nulling them leaves the whole suite green, while the console reports
     * "Metadata confirmed, last confirmed 1 Sep" for a row holding no URL to have confirmed.
     */
    @Test
    void update_aConnectionThatStopsNamingAnyDescriptorUrl_clearsTheFreshnessItNoLongerHas() {

        // given - a generic SAML connection with a confirmed URL, moved onto a directory it cannot derive one for
        // because no application id has ever been recorded for it
        var entity = descriptorConnection(Instant.parse("2026-09-01T00:00:00Z")).toBuilder().providerClientId(null)
                .build();
        when(repository.findByOrganizationIdAndId("default", 11L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme SAML", List.of("acme.example"), IdpProvider.ENTRA, TENANT,
                new SsoProviderConfig(null, entraSamlMetadata(TENANT)));

        // when
        sut.update(11L, request);

        // then - nothing was asked, because there was nothing to ask
        assertThat(firstSavedRow().getSamlMetadataUrl()).isNull();
        assertThat(firstSavedRow().getMetadataReachable()).isNull();
        assertThat(firstSavedRow().getMetadataCheckedAt()).isNull();
        assertThat(firstSavedRow().getMetadataConfirmedAt()).isNull();
        verify(samlMetadataSource, never()).fetchUsableDocument(any());
    }

    /**
     * The permanent downgrade this rule exists to prevent. {@code upsertConnection} replaces Keycloak's configuration
     * wholesale, so a save that omitted the two descriptor keys would remove them: a rotating connection re-saved for
     * an unrelated reason while the customer's endpoint happened to be down would fall back to the pasted certificate
     * and never recover, because the next day's sweep confirms the URL, the console goes green, and
     * {@code SamlBrokerConfigAssertions} reports healthy on the certificate that is now the only thing there.
     */
    @Test
    void update_aRotatingConnectionSavedWhileItsEndpointIsDown_keepsKeycloakFetchingItsOwnCertificates() {

        // given - the URL this row has confirmed before, answering nothing today
        var confirmed = Instant.parse("2026-09-01T00:00:00Z");
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.empty());
        when(repository.findByOrganizationIdAndId("default", 11L))
                .thenReturn(Optional.of(descriptorConnection(confirmed)));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme SAML", List.of("acme.example"), IdpProvider.GENERIC_SAML,
                null, new SsoProviderConfig(null, samlMetadataXml()));

        // when
        sut.update(11L, request);

        // then - the rotation survives the outage
        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(spec.capture());
        assertThat(spec.getValue().providerConfig()).containsEntry("metadataDescriptorUrl", "https://idp.acme/metadata")
                .containsEntry("useMetadataDescriptorUrl", "true").doesNotContainKey("signingCertificate");

        // and the outage is still recorded honestly, ageing the confirmation rather than moving or erasing it
        assertThat(firstSavedRow().getMetadataReachable()).isFalse();
        assertThat(firstSavedRow().getMetadataCheckedAt()).isEqualTo(CLOCK.instant());
        assertThat(firstSavedRow().getMetadataConfirmedAt()).isEqualTo(confirmed);
    }

    /**
     * The other half of both rules, on a URL the row has never confirmed. Keycloak falls back to the certificates the
     * paste carries, because axonia has never reached this address; and the confirmation the <em>old</em> address
     * earned is dropped rather than carried over, since a confirmation is a fact about one URL and not about the
     * connection. Carrying it would have the console draw amber "Confirmation stopped, last confirmed 1 Sep" against an
     * address typed today that has never answered once.
     */
    @Test
    void update_repointedAtAUrlThatHasNeverAnswered_dropsTheConfirmationTheOldUrlEarned() {

        // given
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/moved")).thenReturn(Optional.empty());
        when(repository.findByOrganizationIdAndId("default", 11L))
                .thenReturn(Optional.of(descriptorConnection(Instant.parse("2026-09-01T00:00:00Z"))));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme SAML", List.of("acme.example"), IdpProvider.GENERIC_SAML,
                null, new SsoProviderConfig(null, samlMetadataXml(), "https://idp.acme/moved", null));

        // when
        sut.update(11L, request);

        // then
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo("https://idp.acme/moved");
        assertThat(firstSavedRow().getMetadataConfirmedAt()).isNull();
        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(spec.capture());
        assertThat(spec.getValue().providerConfig()).containsEntry("signingCertificate", "MIIBcert")
                .doesNotContainKey("metadataDescriptorUrl");
    }

    /** An ENABLED generic SAML connection resting on a descriptor URL it has confirmed at {@code confirmedAt}. */
    private static SsoConnectionRecord descriptorConnection(Instant confirmedAt) {

        return SsoConnectionRecord.builder().id(11L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").status(SsoConnectionStatus.ENABLED).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("default-acme-saml").provider(IdpProvider.GENERIC_SAML)
                .samlMetadataUrl("https://idp.acme/metadata").metadataReachable(true).metadataCheckedAt(confirmedAt)
                .metadataConfirmedAt(confirmedAt).build();
    }

    /**
     * An Entra connection's address is built rather than typed, because Keycloak fetches it from inside the private
     * network where no outbound guard sees the request. The application id it is built from is kept on the row, which
     * is the only thing that lets an update recompute the same address.
     */
    @Test
    void create_entraSaml_derivesTheAddressAndKeepsTheApplicationIdItWasBuiltFrom() {

        // given
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme Entra", List.of("acme.example"),
                IdpProvider.ENTRA, TENANT, new SsoProviderConfig(null, entraSamlMetadata(TENANT), null, APPLICATION));

        // when
        sut.create(request);

        // then
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo(entraMetadataUrl(TENANT));
        assertThat(firstSavedRow().getProviderClientId()).isEqualTo(APPLICATION);
    }

    /**
     * The path round 1 created and nothing exercised: a derived Entra URL that <em>answers</em>. The document it serves
     * replaces the paste and is then what every downstream reader sees - {@code EntraTenantGuard} binds the tenant
     * against it, {@code addressOf} takes the stored SSO destination from it, and the broker map is built from it.
     *
     * <p>
     * The fetched document deliberately carries a different SSO destination from the paste, because that is the only
     * way to tell which of the two the write actually read.
     */
    @Test
    void create_entraSamlWhoseDerivedUrlAnswers_readsTheServedDocumentRatherThanThePaste() {

        // given
        var served = samlMetadata("https://sts.windows.net/" + TENANT + "/",
                "https://login.microsoftonline.com/served");
        when(samlMetadataSource.fetchUsableDocument(entraMetadataUrl(TENANT))).thenReturn(Optional.of(served));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme Entra", List.of("acme.example"),
                IdpProvider.ENTRA, TENANT, new SsoProviderConfig(null, entraSamlMetadata(TENANT), null, APPLICATION));

        // when
        sut.create(request);

        // then - the served document is what the row and the broker were built from
        assertThat(firstSavedRow().getSamlSsoUrl()).isEqualTo("https://login.microsoftonline.com/served");
        assertThat(firstSavedRow().getMetadataReachable()).isTrue();
        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(spec.capture());
        assertThat(spec.getValue().providerConfig())
                .containsEntry("singleSignOnServiceUrl", "https://login.microsoftonline.com/served")
                .containsEntry("metadataDescriptorUrl", entraMetadataUrl(TENANT))
                .containsEntry("useMetadataDescriptorUrl", "true").doesNotContainKey("signingCertificate");
    }

    /**
     * The body the console's Entra SAML tile sends: two identifiers and no pasted document at all. Every other Entra
     * SAML test here carries a paste beside the application id, so this is the shape that would fail as a whole
     * connection rather than as a field - {@link EntraTenantGuard} binds the directory against a metadata document, and
     * on this body the only document that exists is the one the derived address served.
     */
    @Test
    void create_entraSamlFromTwoIdentifiersAndNoPaste_bindsTheTenantAgainstTheDocumentItFetched() {

        // given
        when(samlMetadataSource.fetchUsableDocument(entraMetadataUrl(TENANT)))
                .thenReturn(Optional.of(entraSamlMetadata(TENANT)));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme Entra", List.of("acme.example"),
                IdpProvider.ENTRA, TENANT, new SsoProviderConfig(null, null, null, APPLICATION));

        // when
        var actual = sut.create(request);

        // then - a brokered connection, resting on the address rather than on a document anybody typed
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.ENABLED);
        assertThat(firstSavedRow().getAadTenantId()).isEqualTo(TENANT);
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo(entraMetadataUrl(TENANT));
        assertThat(firstSavedRow().getProviderClientId()).isEqualTo(APPLICATION);
        var spec = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(spec.capture());
        assertThat(spec.getValue().providerConfig()).containsEntry("metadataDescriptorUrl", entraMetadataUrl(TENANT))
                .containsEntry("useMetadataDescriptorUrl", "true");
    }

    /**
     * The same body when the derived address answers nothing, which is what the console's tile promises an
     * administrator: the connection is kept as a DRAFT carrying its address, and the document can be pasted at the
     * Connect step. Failing the write instead would refuse a configuration change because somebody else's server was
     * down, and inventing a sign-on destination would put a value into Keycloak that no provider ever published.
     */
    @Test
    void create_entraSamlWhoseDerivedUrlAnswersNothing_staysADraftCarryingTheAddress() {

        // given - nothing served, which is every application whose SAML sign-on is not configured yet
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme Entra", List.of("acme.example"),
                IdpProvider.ENTRA, TENANT, new SsoProviderConfig(null, null, null, APPLICATION));

        // when
        var actual = sut.create(request);

        // then - the address and the application id are kept, and the verdict is recorded as asked-and-refused
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.DRAFT);
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo(entraMetadataUrl(TENANT));
        assertThat(firstSavedRow().getProviderClientId()).isEqualTo(APPLICATION);
        assertThat(firstSavedRow().getMetadataReachable()).isFalse();
        assertThat(firstSavedRow().getMetadataCheckedAt()).isEqualTo(CLOCK.instant());
        verify(identityBrokerAdmin, never()).upsertConnection(any());
    }

    /**
     * The write that used to demote a live connection, and is now refused.
     *
     * <p>
     * This route replaces the whole connection and no metadata document is stored on the row, so a body carrying none
     * over an ENABLED connection whose address answers nothing left the write with nothing to broker from:
     * {@code SsoProviderConfigMapper#isSamlDraft} was true, the connection was saved as a DRAFT and its
     * {@code samlSsoUrl} went with it, while the broker was never called and the routing rows were never touched - so
     * Keycloak went on signing people in through a connection the console then drew as a draft, with nothing left to
     * repair it from but a pasted document.
     *
     * <p>
     * Nothing is written at all, which is the assertion that matters: a refusal that threw after a partial save would
     * be no better than the demotion, and the transaction rolling back is not something this unit test can see.
     *
     * <p>
     * The refusal is narrow, and the other two sides of it are pinned elsewhere rather than restated here. That the
     * same body still passes over a DRAFT is
     * {@code update_recheckOfADraftWhoseDerivedAddressStillAnswersNothing_recordsOnlyThatItWasAsked} - the console's
     * re-check is exactly this shape and has to keep working. That a status other than ENABLED is left alone is
     * {@code update_samlClearingTheMetadataOfAConnectionThatIsNotLiveDropsBothFactsThatRestedOnIt}.
     */
    @Test
    void update_aSamlBodyCarryingNoMetadataOverALiveConnection_isRefusedRatherThanDemotingIt() {

        // given - a live connection resting on a descriptor URL that is down today, and a body that pastes nothing
        when(samlMetadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.empty());
        when(repository.findByOrganizationIdAndId("default", 11L))
                .thenReturn(Optional.of(descriptorConnection(Instant.parse("2026-09-01T00:00:00Z")).toBuilder()
                        .samlSsoUrl("https://idp.acme/saml/sso").build()));
        var request = new UpdateSsoConnectionRequest("Acme SAML", List.of("acme.example"), IdpProvider.GENERIC_SAML,
                null, new SsoProviderConfig(null, null));

        // when/then
        assertThatThrownBy(() -> sut.update(11L, request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("signing people in");
        verify(repository, never()).save(any());
        verify(identityBrokerAdmin, never()).upsertConnection(any());
    }

    private static final Instant PROVED_AT = Instant.parse("2026-08-20T00:00:00Z");

    /**
     * The shape this task exists for: a DRAFT resting on its derived address with no document anywhere, which is what
     * the console's Entra SAML tile creates whenever SAML sign-on has not been finished at the provider yet.
     */
    private static SsoConnectionRecord strandedEntraDraft() {

        return SsoConnectionRecord.builder().id(11L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme Entra").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("default-acme-entra").provider(IdpProvider.ENTRA).aadTenantId(TENANT)
                .providerClientId(APPLICATION).samlMetadataUrl(entraMetadataUrl(TENANT)).metadataReachable(false)
                .metadataCheckedAt(Instant.parse("2026-09-01T00:00:00Z")).tenantProvedAt(PROVED_AT).build();
    }

    /**
     * The console's re-check, which is the only way out of the shape above. {@code SsoWatchUnit} sweeps ENABLED
     * connections only, so this row's freshness columns never move on their own, and the one console gesture that wrote
     * anything demanded a pasted document - the very thing this tile exists to remove. The gesture re-drives this write
     * with an empty {@code providerConfig}, and {@link SamlMetadataUrlSource#resolvedInto} re-derives the same address
     * from the stored directory and application ids and asks it again.
     *
     * <p>
     * A re-check that finds the address answering finishes the setup outright: the served document is what the tenant
     * is bound against, what {@code samlSsoUrl} is taken from and what the broker map is built from, so the connection
     * leaves DRAFT with nothing typed.
     */
    @Test
    void update_recheckOfADraftWhoseDerivedAddressHasStartedAnswering_brokersItWithNoPaste() {

        // given - the body the re-check sends: everything carried forward, and no provider configuration at all
        when(samlMetadataSource.fetchUsableDocument(entraMetadataUrl(TENANT)))
                .thenReturn(Optional.of(entraSamlMetadata(TENANT)));
        when(repository.findByOrganizationIdAndId("default", 11L)).thenReturn(Optional.of(strandedEntraDraft()));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme Entra", List.of("acme.example"), IdpProvider.ENTRA, TENANT,
                new SsoProviderConfig(null, null));

        // when
        var actual = sut.update(11L, request);

        // then
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.ENABLED);
        assertThat(lastBrokerSpec().providerConfig()).containsEntry("metadataDescriptorUrl", entraMetadataUrl(TENANT))
                .containsEntry("useMetadataDescriptorUrl", "true")
                .containsEntry("singleSignOnServiceUrl", "https://login.microsoftonline.com/" + TENANT + "/saml2");

        // and the row records the confirmation it has just earned, from the injected clock
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo(entraMetadataUrl(TENANT));
        assertThat(firstSavedRow().getMetadataReachable()).isTrue();
        assertThat(firstSavedRow().getMetadataConfirmedAt()).isEqualTo(CLOCK.instant());
        // and the root it has just been put on: this is the save that turns a stranded draft into a connection whose
        // sign-ins can prove a directory, and the row is the only place that fact is written down
        assertThat(lastSavedRow().getSamlTrustRoot()).isEqualTo(SamlTrustRoot.DESCRIPTOR_URL);
    }

    /**
     * The half that goes wrong quietly. A re-check whose fetch fails again has to leave the connection exactly where it
     * was and record only that it was asked: same DRAFT status, same {@code samlSsoUrl}, same address, same application
     * id, same directory, nothing cleared, and no identity provider written at the broker - the row has no
     * {@code idpEntityId} to hand it and inventing one would put a value into Keycloak that no provider published.
     *
     * <p>
     * {@code metadata_checked_at} moves because this write did ask. {@code metadata_confirmed_at} does not, because
     * nothing answered, and a re-check that nudged it forward would have the console draw "Metadata confirmed" over an
     * address that has never once served a document.
     */
    @Test
    void update_recheckOfADraftWhoseDerivedAddressStillAnswersNothing_recordsOnlyThatItWasAsked() {

        // given - the same body, over an address that is still not answering
        when(repository.findByOrganizationIdAndId("default", 11L)).thenReturn(Optional.of(strandedEntraDraft()));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme Entra", List.of("acme.example"), IdpProvider.ENTRA, TENANT,
                new SsoProviderConfig(null, null));

        // when
        var actual = sut.update(11L, request);

        // then - nothing about the connection changed
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.DRAFT);
        verify(identityBrokerAdmin, never()).upsertConnection(any());
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo(entraMetadataUrl(TENANT));
        assertThat(firstSavedRow().getProviderClientId()).isEqualTo(APPLICATION);
        assertThat(firstSavedRow().getAadTenantId()).isEqualTo(TENANT);
        assertThat(firstSavedRow().getEmailDomains()).containsExactly("acme.example");
        // The tenant proof rather than samlSsoUrl, which no DRAFT holds: this branch hard-codes samlSsoUrl to null,
        // so asserting it unchanged against a fixture that is also null is an assertion nothing could ever break.
        // The proof is a value the row really carries, and a write that read this body as a repoint would drop it
        // and revoke every domain it vouched for.
        assertThat(firstSavedRow().getTenantProvedAt()).isEqualTo(PROVED_AT);
        verify(emailDomainClaims, never()).revokeVouchedBy(any(), any());

        // and only the record of having asked moved
        assertThat(firstSavedRow().getMetadataReachable()).isFalse();
        assertThat(firstSavedRow().getMetadataCheckedAt()).isEqualTo(CLOCK.instant());
        assertThat(firstSavedRow().getMetadataConfirmedAt()).isNull();
    }

    /**
     * Repointing a connection at another directory moves its metadata address with it, in the same write that takes
     * down the tenant proof. A row left naming the old directory's descriptor would have Keycloak validating the new
     * tenant's assertions against the old tenant's certificates.
     */
    @Test
    void update_entraSamlRepointedAtAnotherDirectory_rebuildsTheMetadataAddress() {

        // given
        var entity = SsoConnectionRecord.builder().id(9L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme Entra").status(SsoConnectionStatus.ENABLED).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("default-acme-entra").provider(IdpProvider.ENTRA).aadTenantId(TENANT)
                .providerClientId(APPLICATION).samlMetadataUrl(entraMetadataUrl(TENANT)).build();
        when(repository.findByOrganizationIdAndId("default", 9L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme Entra", List.of("acme.example"), IdpProvider.ENTRA,
                VICTIM_TENANT, new SsoProviderConfig(null, entraSamlMetadata(VICTIM_TENANT)));

        // when
        sut.update(9L, request);

        // then - the stored application id is what the new address is rebuilt from, so a rename never loses it
        assertThat(firstSavedRow().getSamlMetadataUrl()).isEqualTo(entraMetadataUrl(VICTIM_TENANT));
        assertThat(firstSavedRow().getProviderClientId()).isEqualTo(APPLICATION);
    }

    /**
     * A proof earned on Microsoft's keys does not survive the connection falling back to the administrator's own, and
     * the email domains it vouched for fall with it, through the same revocation a repoint triggers.
     */
    @Test
    void update_anEntraSamlConnectionFallingBackToAPastedCertificate_dropsTheProofAndRevokesItsDomains() {

        // given - an Entra SAML connection proved on its descriptor URL, whose re-fetch answers nothing this time
        var stored = SsoConnectionRecordMother.entra().id(7L).organizationId("default").protocol(SsoProtocol.SAML)
                .aadTenantId(TENANT).providerClientId(APPLICATION).samlMetadataUrl(entraMetadataUrl(TENANT))
                .metadataConfirmedAt(null).samlTrustRoot(SamlTrustRoot.DESCRIPTOR_URL)
                .tenantProvedAt(Instant.parse("2026-08-01T00:00:00Z")).keycloakIdpAlias("default-acme-entra").build();
        when(repository.findByOrganizationIdAndId("default", 7L)).thenReturn(Optional.of(stored));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        when(samlMetadataSource.fetchUsableDocument(entraMetadataUrl(TENANT))).thenReturn(Optional.empty());
        var request = new UpdateSsoConnectionRequest("Acme Entra", List.of("acme.example"), IdpProvider.ENTRA, TENANT,
                new SsoProviderConfig(null, entraSamlMetadata(TENANT), null, APPLICATION));

        // when
        sut.update(7L, request);

        // then - no confirmation on the row and no answer now keeps the URL off the broker config, so the pasted
        // document is the root the write puts the row on, and the stamp resting on Microsoft's keys cannot survive it
        assertThat(lastSavedRow().getSamlTrustRoot()).isEqualTo(SamlTrustRoot.PASTED_CERTIFICATE);
        assertThat(lastSavedRow().getTenantProvedAt()).isNull();
        verify(emailDomainClaims).revokeVouchedBy("default", 7L);
    }

    @Test
    void verify_passesTheConnectionsProviderAndDomainsToTheBroker() {

        // given - verification re-derives the intended mappers from the vendor, so the vendor must reach it. The
        // domain has to be proved for the same reason it is proved on the write path: verification asserts what
        // Keycloak was actually told to route, and an unproved domain is never told to it.
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .provider(IdpProvider.ENTRA).samlTrustRoot(SamlTrustRoot.DESCRIPTOR_URL)
                .samlMetadataUrl("https://idp.acme/federationmetadata.xml").build();
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example"));
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(identityBrokerAdmin.verifyConnection(any())).thenReturn(IdentityBrokerAdmin.ConnectionCheck.ok());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        sut.verify(1L);

        // then
        var captor = ArgumentCaptor.forClass(IdentityBrokerAdmin.ConnectionCheckSpec.class);
        verify(identityBrokerAdmin).verifyConnection(captor.capture());
        assertThat(captor.getValue().baseAlias()).isEqualTo("acme-okta");
        assertThat(captor.getValue().organizationId()).isEqualTo("default");
        assertThat(captor.getValue().provider()).isEqualTo(IdpProvider.ENTRA);
        assertThat(captor.getValue().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("acme.example", "acme-okta"));
        // both halves of the claim verification cross-checks against Keycloak: which keys the row says it rests on,
        // and, on the descriptor root, the one address those keys are supposed to have come from
        assertThat(captor.getValue().samlTrustRoot()).isEqualTo(SamlTrustRoot.DESCRIPTOR_URL);
        assertThat(captor.getValue().samlMetadataUrl()).isEqualTo("https://idp.acme/federationmetadata.xml");
    }

    // ── Email-domain verification ─────────────────────────────────────

    /**
     * A domain becomes routable when it is verified, not when it is typed. Until the TXT record is published the
     * connection saves and brokers, and the domain simply routes nobody: the alternative, refusing the whole
     * connection, would make the setup order "DNS first, SSO second" for a customer whose administrator often has
     * neither in hand at the same time.
     */
    @Test
    void create_unverifiedEmailDomain_isNotReconciledToKeycloak() {

        // given - nothing proved for this Organization, which is where every tenant starts
        var request = oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec");
        stubDraftThenEnabled(SsoProtocol.OIDC, "acme-okta");

        // when
        sut.create(request);

        // then - the same request used to hand Keycloak ["acme.example"] on the word of whoever typed it
        assertThat(lastBrokerSpec().organizationDomains()).isEmpty();
        // the security-relevant half: an unverified domain must never be bound to an identity provider via a route
        // either, not only be absent from the Organization's reconciled domain list above.
        assertThat(lastBrokerSpec().routes()).isEmpty();
    }

    @Test
    void create_verifiedEmailDomain_isReconciledToKeycloak() {

        // given
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example"));
        var request = oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec");
        stubDraftThenEnabled(SsoProtocol.OIDC, "acme-okta");

        // when
        sut.create(request);

        // then
        assertThat(lastBrokerSpec().organizationDomains()).containsExactly("acme.example");
        assertThat(lastBrokerSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("acme.example", lastBrokerSpec().baseAlias()));
    }

    @Test
    void create_reconcilesOnlyTheVerifiedSubsetOfWhatWasTyped() {

        // given - one domain proved, one merely claimed
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example"));
        var request = oidcRequest("Acme Okta", List.of("acme.example", "gmail.com"), "https://acme.okta.com", "cid",
                "sec");
        stubDraftThenEnabled(SsoProtocol.OIDC, "acme-okta");

        // when
        sut.create(request);

        // then
        assertThat(lastBrokerSpec().organizationDomains()).containsExactly("acme.example");
        // gmail.com must never surface as a route either - the same unverified-domain squat.
        assertThat(lastBrokerSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("acme.example", lastBrokerSpec().baseAlias()));
    }

    @Test
    void create_verifiedDomainTypedInAnotherCase_stillRoutes() {

        // given - claims are stored lower-cased, connections carry whatever was typed
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example"));
        var request = oidcRequest("Acme Okta", List.of("ACME.Example"), "https://acme.okta.com", "cid", "sec");
        stubDraftThenEnabled(SsoProtocol.OIDC, "acme-okta");

        // when
        sut.create(request);

        // then
        assertThat(lastBrokerSpec().organizationDomains()).containsExactly("acme.example");
        assertThat(lastBrokerSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("acme.example", lastBrokerSpec().baseAlias()));
    }

    @Test
    void create_storesEveryTypedDomainEvenWhenNoneIsVerified() {

        // given - the row is what the UI shows an administrator, so it keeps the unproved domains
        var request = oidcRequest("Acme Okta", List.of("acme.example", "acme.corp"), "https://acme.okta.com", "cid",
                "sec");
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        // when
        sut.create(request);

        // then
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(SsoConnectionRecord::getEmailDomains)
                .containsOnly(List.of("acme.example", "acme.corp"));
    }

    @Test
    void update_unverifiedEmailDomain_isNotReconciledToKeycloak() {

        // given - an existing connection is not grandfathered: its next write reconciles only what is proved
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme Okta", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null),
                        null));

        // when
        sut.update(1L, request);

        // then
        assertThat(lastBrokerSpec().organizationDomains()).isEmpty();
        assertThat(lastBrokerSpec().routes()).isEmpty();
    }

    @Test
    void verify_doesNotAssertRoutingForAnUnverifiedDomain() {

        // given - health re-checks what Keycloak was told; an unproved domain was never told to it, so asserting it
        // would report every connection with an outstanding claim UNHEALTHY
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(identityBrokerAdmin.verifyConnection(any())).thenReturn(IdentityBrokerAdmin.ConnectionCheck.ok());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        sut.verify(1L);

        // then
        var captor = ArgumentCaptor.forClass(IdentityBrokerAdmin.ConnectionCheckSpec.class);
        verify(identityBrokerAdmin).verifyConnection(captor.capture());
        assertThat(captor.getValue().routes()).isEmpty();
    }

    /**
     * The other half of the item this feature exists for. Provisioning verifies every route it writes; the on-demand
     * health check described one alias and one domain, and {@code expectedDomain()} then took the first of them - so a
     * connection covering a fraction of the people it claims reported healthy from the Verify button, which is the very
     * button an administrator presses once a DNS record has propagated.
     *
     * <p>
     * The fix is that the check is sourced from the same {@code routesFor} the write path provisions from, rather than
     * restating a route set of its own. That coupling is what this asserts, and it is what makes the badge follow
     * automatically when route assignment fans out across every routable domain: the two cannot drift, because there is
     * only one derivation.
     */
    @Test
    void verify_checksTheSameRouteSetAWriteWouldProvision() {

        // given a connection declaring two domains, both proved
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example", "acme.co.uk"));
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example", "acme.co.uk"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(identityBrokerAdmin.verifyConnection(any())).thenReturn(IdentityBrokerAdmin.ConnectionCheck.ok());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme Okta", List.of("acme.example", "acme.co.uk"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null),
                        null));

        // when the same connection is written and then checked
        sut.update(1L, request);
        sut.verify(1L);

        // then the check asserts exactly the routes the write provisioned - not a subset, and not a set of its own
        var written = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(written.capture());
        var checked = ArgumentCaptor.forClass(IdentityBrokerAdmin.ConnectionCheckSpec.class);
        verify(identityBrokerAdmin).verifyConnection(checked.capture());

        assertThat(checked.getValue().baseAlias()).isEqualTo("acme-okta");
        assertThat(checked.getValue().routes()).isEqualTo(written.getValue().routes());
    }

    // ── Per-domain routing (roadmap 0035) ─────────────────────────────────────

    /**
     * The whole point of the feature. A connection declaring two proved domains has to route both of them, each to an
     * identity provider of its own with its own alias and reply URL: a route for the first domain alone leaves
     * everybody at the second one unrouted while the connection reports itself healthy. Roadmap 0035 was written when a
     * provider's {@code kc.org.domain} held exactly one name; since Keycloak 26.8 the route is the Organization
     * domain's {@code identityProviderAlias}, and the per-domain provider is kept because every federated identity
     * already hangs off the alias it was created under.
     */
    @Test
    void create_routesEveryVerifiedDomainTheAdministratorDeclared() {

        // given
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example", "acme.co.uk"));
        stubDraftThenEnabled(SsoProtocol.OIDC, "acme-okta");

        // when
        sut.create(
                oidcRequest("Acme Okta", List.of("acme.example", "acme.co.uk"), "https://acme.okta.com", "cid", "sec"));

        // then - the base alias goes to the first domain, which is the alias federated identities already hang off;
        // every other domain gets one derived from it
        assertThat(lastBrokerSpec().routes()).containsExactly(
                new IdentityBrokerAdmin.BrokerRoute("acme.example", lastBrokerSpec().baseAlias()),
                new IdentityBrokerAdmin.BrokerRoute("acme.co.uk", lastBrokerSpec().baseAlias() + "--acme-co-uk"));
    }

    /**
     * {@code routedDomains} is not {@code emailDomains}: a domain the customer still declares keeps its base-alias
     * reservation row after the DNS proof lapses (see {@link ConnectionRouting#persist}), so the row survives while the
     * domain itself stops routing. Reading row existence instead of {@link ConnectionRouting#routesOf} would report
     * that lapsed domain as still routing, which is the exact dishonesty this feature exists to remove.
     */
    @Test
    void list_reportsRoutedDomainsAsOnlyTheDomainsCurrentlyRouting() {

        // given - acme.example's proof has lapsed but its base-alias row survives; acme.co.uk is still proved
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.co.uk"));
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example", "acme.co.uk"), "acme-okta");
        when(repository.findByOrganizationId("default")).thenReturn(List.of(entity));
        when(routeRepository.findBySsoConnectionId(1L)).thenReturn(List.of(routeRow(1L, "acme.example", "acme-okta"),
                routeRow(1L, "acme.co.uk", "acme-okta--acme-co-uk")));

        // when
        var actual = sut.list().get(0);

        // then - emailDomains still carries both, routedDomains carries only the one actually routing
        assertThat(actual.emailDomains()).containsExactly("acme.example", "acme.co.uk");
        assertThat(actual.routedDomains()).containsExactly("acme.co.uk");
    }

    /**
     * The reachable half of the same lie, and the one a proved-domain list cannot avoid telling. Proving a domain
     * stamps a claim; only a connection write reaches Keycloak. So between the administrator clicking Verify and their
     * next save the domain is declared, proved, and served by no identity provider at all - and a marker read from what
     * is proved would call that routing while its members still meet a password prompt.
     */
    @Test
    void list_doesNotReportADomainProvedSinceTheLastWriteAsRouting() {

        // given - both domains are declared and proved, but only acme.example has ever been provisioned
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example", "acme.co.uk"));
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example", "acme.co.uk"), "acme-okta");
        when(repository.findByOrganizationId("default")).thenReturn(List.of(entity));
        when(routeRepository.findBySsoConnectionId(1L)).thenReturn(List.of(routeRow(1L, "acme.example", "acme-okta")));

        // when
        var actual = sut.list().get(0);

        // then
        assertThat(actual.emailDomains()).containsExactly("acme.example", "acme.co.uk");
        assertThat(actual.routedDomains()).containsExactly("acme.example");
    }

    @Test
    void create_persistsOneRouteRowPerRoutedDomain() {

        // given
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example", "acme.co.uk"));
        stubDraftThenEnabled(SsoProtocol.OIDC, "acme-okta");

        // when
        sut.create(
                oidcRequest("Acme Okta", List.of("acme.example", "acme.co.uk"), "https://acme.okta.com", "cid", "sec"));

        // then - sso_connection_domain is authoritative for routing, so the next write reuses these aliases rather
        // than deriving fresh ones and orphaning the federated identities on the old ones
        var saved = ArgumentCaptor.<List<SsoConnectionDomainRecord>>captor();
        verify(routeRepository).saveAll(saved.capture());
        assertThat(saved.getValue())
                .extracting(SsoConnectionDomainRecord::getDomain, SsoConnectionDomainRecord::getKeycloakIdpAlias,
                        SsoConnectionDomainRecord::getSsoConnectionId)
                .containsExactly(tuple("acme.example", lastBrokerSpec().baseAlias(), 20L),
                        tuple("acme.co.uk", lastBrokerSpec().baseAlias() + "--acme-co-uk", 20L));
    }

    /**
     * A Keycloak Organization holds one domain list, shared by every connection it has, and the reconciler writes
     * exactly what it is given so that a removed domain can actually leave. That makes the union the caller's to
     * compute: passing only the connection being written would blank every sibling connection's routing.
     */
    @Test
    void create_passesTheUnionOfEveryConnectionsDomainsAsTheOrganizationDomains() {

        // given - a sibling connection already routes first.example
        when(emailDomainClaims.provedDomainsOf("default"))
                .thenReturn(provedByRecord("first.example", "second.example"));
        when(routeRepository.findByOrganizationId("default"))
                .thenReturn(List.of(routeRow(9L, "first.example", "default-first")));
        stubDraftThenEnabled(SsoProtocol.OIDC, "acme-okta");

        // when
        sut.create(oidcRequest("Acme Okta", List.of("second.example"), "https://acme.okta.com", "cid", "sec"));

        // then
        assertThat(lastBrokerSpec().organizationDomains()).containsExactlyInAnyOrder("first.example", "second.example");
        assertThat(lastBrokerSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("second.example", lastBrokerSpec().baseAlias()));
    }

    @Test
    void update_dropsTheRouteOfADomainNoLongerDeclared() {

        // given - a connection routing two domains, of which the administrator keeps one
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example", "acme.co.uk"));
        var dropped = routeRow(1L, "acme.co.uk", "acme-okta--acme-co-uk");
        stubExistingRoutes(routeRow(1L, "acme.example", "acme-okta"), dropped);
        stubUpdatableConnection("acme-okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("acme.example")));

        // then - the row goes ...
        assertThat(deletedRoutes()).containsExactly(dropped);

        // ... the route goes ...
        assertThat(lastBrokerSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("acme.example", "acme-okta"));

        // ... and the identity provider it left behind is named for deletion, which is the half that had no producer
        // at all: without it a removed domain's provider keeps answering forever.
        assertThat(lastBrokerSpec().retiredAliases()).containsExactly("acme-okta--acme-co-uk");
        assertThat(lastBrokerSpec().organizationDomains()).containsExactly("acme.example");
    }

    /**
     * Under-reporting {@code ownedAliases} is loud rather than silent - the adapter answers {@code sso_alias_in_use} -
     * but it is still an ordinary update refused, and it fires the moment a connection routes a second domain.
     */
    @Test
    void update_namesEveryAliasTheConnectionAlreadyProvisionedAsItsOwn() {

        // given
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example", "acme.co.uk"));
        stubExistingRoutes(routeRow(1L, "acme.example", "acme-okta"),
                routeRow(1L, "acme.co.uk", "acme-okta--acme-co-uk"));
        stubUpdatableConnection("acme-okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("acme.example", "acme.co.uk")));

        // then - and nothing wider: an alias a sibling connection provisioned must still be refused
        assertThat(lastBrokerSpec().ownedAliases()).containsExactly("acme-okta", "acme-okta--acme-co-uk");
        assertThat(lastBrokerSpec().retiredAliases()).isEmpty();
    }

    /**
     * The base alias is a one-time grant. A domain that already holds an alias keeps it, whatever that alias looks
     * like, because renaming it orphans every {@code federated_identity} row hanging off it.
     */
    @Test
    void update_keepsTheAliasADomainIsAlreadyRoutedUnder() {

        // given - a legacy row whose alias no derivation would ever produce
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example", "acme.co.uk"));
        stubExistingRoutes(routeRow(1L, "acme.co.uk", "legacy-ping"));
        stubUpdatableConnection("acme-okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("acme.example", "acme.co.uk")));

        // then - acme.co.uk keeps legacy-ping, and acme.example does NOT get the base alias: it is already spent
        assertThat(lastBrokerSpec().routes()).containsExactly(
                new IdentityBrokerAdmin.BrokerRoute("acme.example", "acme-okta--acme-example"),
                new IdentityBrokerAdmin.BrokerRoute("acme.co.uk", "legacy-ping"));
        assertThat(lastBrokerSpec().retiredAliases()).isEmpty();

        // and only the domain it did not already route is inserted
        var saved = ArgumentCaptor.<List<SsoConnectionDomainRecord>>captor();
        verify(routeRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(SsoConnectionDomainRecord::getDomain).containsExactly("acme.example");
    }

    /**
     * The union has to be taken over the connection's <em>new</em> routes, not over the rows it is about to replace, or
     * a domain the customer just removed is merged straight back in and never leaves Keycloak.
     */
    @Test
    void update_excludesTheConnectionsOwnOldRowsFromTheOrganizationUnion() {

        // given
        when(emailDomainClaims.provedDomainsOf("default"))
                .thenReturn(provedByRecord("kept.example", "sibling.example", "stale.example"));
        var stale = routeRow(1L, "stale.example", "acme-okta");
        when(routeRepository.findBySsoConnectionId(1L)).thenReturn(List.of(stale));
        when(routeRepository.findByOrganizationId("default"))
                .thenReturn(List.of(stale, routeRow(9L, "sibling.example", "default-sibling")));
        stubUpdatableConnection("acme-okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("kept.example")));

        // then
        assertThat(lastBrokerSpec().organizationDomains()).containsExactlyInAnyOrder("sibling.example", "kept.example");
    }

    /**
     * {@code EmailDomainClaims.normalised} makes no judgement about a domain's shape, and a connection saved before the
     * claim table existed may carry anything at all. Alias derivation escapes dots and hyphens into one another, which
     * only tells two domains apart while a hyphen can never sit beside a dot - {@code ab-.cd.com} and
     * {@code ab.-cd.com} derive one and the same alias, and the second write would repoint the first domain's members.
     * A malformed domain is dropped from routing rather than refused: it comes from the claim table, not from the
     * request, so refusing would make the connection uneditable over a row its administrator cannot see from this form.
     */
    @Test
    void update_malformedVerifiedDomain_isNotRoutedAndNeverReachesAliasDerivation() {

        // given
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("ab-.cd.com", "acme.example"));
        stubUpdatableConnection("acme-okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("ab-.cd.com", "acme.example")));

        // then
        assertThat(lastBrokerSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("acme.example", "acme-okta"));
        assertThat(lastBrokerSpec().organizationDomains()).containsExactly("acme.example");
    }

    /**
     * A fanned-out connection provisioned one identity provider per domain. Removing only the base one leaves live
     * login routes pointing at a connection nobody owns any more.
     */
    @Test
    void delete_removesEveryAliasTheConnectionRoutesAndItsRouteRows() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example", "acme.co.uk"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(routeRepository.findBySsoConnectionId(1L)).thenReturn(List.of(routeRow(1L, "acme.example", "acme-okta"),
                routeRow(1L, "acme.co.uk", "acme-okta--acme-co-uk")));

        // when
        sut.delete(1L);

        // then - the base alias is asked about once, not twice, even though a route also carries it
        verify(duplicateAliasGuard).requireSoleHolder("acme-okta");
        verify(duplicateAliasGuard).requireSoleHolder("acme-okta--acme-co-uk");
        verify(identityBrokerAdmin).removeConnection("default", List.of("acme-okta", "acme-okta--acme-co-uk"));
        verify(routeRepository).deleteBySsoConnectionId(1L);
        verify(repository).deleteById(1L);
    }

    /** A derived alias is a realm-global name of its own, so an update has to ask about it separately. */
    @Test
    void update_asksWhetherEveryAliasTheConnectionHoldsIsSolelyHeld() {

        // given
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example"));
        stubExistingRoutes(routeRow(1L, "acme.co.uk", "acme-okta--acme-co-uk"));
        stubUpdatableConnection("acme-okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("acme.example")));

        // then
        verify(duplicateAliasGuard).requireSoleHolder("acme-okta");
        verify(duplicateAliasGuard).requireSoleHolder("acme-okta--acme-co-uk");
    }

    /**
     * The reachable production sequence this list exists to refuse, step by step. V86 backfills one route row per
     * existing connection carrying the base alias every current member's {@code federated_identity} rows hang off, and
     * V81 backfilled every claim UNVERIFIED. So the first administrator to prove their second domain and press Save
     * arrives here with one persisted row whose domain is declared and unproved, and one newly proved domain that is
     * not it.
     *
     * <p>
     * Computing retirement from routability rather than from the declaration named that base alias, the adapter's
     * "never delete what this call is writing" filter did not cover it because the fan-out no longer writes it, and the
     * legacy identity provider was deleted outright - irrecoverably, and because the customer proved a domain.
     */
    @Test
    void update_provingASecondDomainNeverRetiresTheAliasTheFirstOneHolds() {

        // given only the second domain is proved, and the connection still declares both
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("second.example"));
        stubExistingRoutes(routeRow(1L, "first.example", "okta"));
        stubUpdatableConnection("okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("first.example", "second.example")));

        // then neither of them is handed to the adapter for deletion ...
        assertThat(lastBrokerSpec().retiredAliases()).doesNotContain("okta", "okta--first-example");
        assertThat(lastBrokerSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("second.example", "okta--second-example"));

        // ... and first.example keeps its row, so re-proving it later returns it to the same provider rather than
        // stranding its members on an alias nothing points at
        assertThat(deletedRoutes()).isEmpty();
    }

    /**
     * The same defect one level down, with no base alias involved: a TXT record lapses and the next save - even one
     * that only changed the display name - would have deleted that domain's provider while the customer was still
     * declaring the domain.
     */
    @Test
    void update_aDomainWhoseProofLapsedIsNotRetired() {

        // given two domains declared, of which only one is still proved
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("acme.example"));
        stubExistingRoutes(routeRow(1L, "acme.example", "acme-okta"),
                routeRow(1L, "acme.co.uk", "acme-okta--acme-co-uk"));
        stubUpdatableConnection("acme-okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("acme.example", "acme.co.uk")));

        // then it stops routing, and only that
        assertThat(lastBrokerSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("acme.example", "acme-okta"));
        assertThat(lastBrokerSpec().retiredAliases()).isEmpty();
    }

    /**
     * The case the adapter's own filter used to be all that stood in the way: no route at all. The spec then provisions
     * the base alias and nothing else, so an alias named in {@code retiredAliases} would be deleted by a call that is
     * simultaneously the only thing keeping the connection alive.
     */
    @Test
    void update_everyDeclaredDomainUnverified_routesNothingAndRetiresNothing() {

        // given nothing at all is proved for this Organization, which is where every tenant starts
        stubExistingRoutes(routeRow(1L, "acme.example", "acme-okta"),
                routeRow(1L, "acme.co.uk", "acme-okta--acme-co-uk"));
        stubUpdatableConnection("acme-okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("acme.example", "acme.co.uk")));

        // then
        assertThat(lastBrokerSpec().routes()).isEmpty();
        assertThat(lastBrokerSpec().retiredAliases()).isEmpty();
        assertThat(lastBrokerSpec().baseAlias()).isEqualTo("acme-okta");
    }

    /**
     * Even the customer's own removal does not retire the base alias. It is what
     * {@code sso_connection.keycloak_idp_alias} still points at and what every pre-existing member is federated on, and
     * deleting the whole connection removes it explicitly - so a write never has to.
     */
    @Test
    void update_removingTheDomainHoldingTheBaseAlias_dropsItsRowButNeverRetiresTheAlias() {

        // given
        when(emailDomainClaims.provedDomainsOf("default"))
                .thenReturn(provedByRecord("first.example", "second.example"));
        var base = routeRow(1L, "first.example", "acme-okta");
        stubExistingRoutes(base, routeRow(1L, "second.example", "acme-okta--second-example"));
        stubUpdatableConnection("acme-okta");

        // when the administrator takes first.example off the connection
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("second.example")));

        // then the row goes, because the customer no longer declares the domain ...
        assertThat(deletedRoutes()).containsExactly(base);
        // ... but the provider does not
        assertThat(lastBrokerSpec().retiredAliases()).doesNotContain("acme-okta");
    }

    /**
     * A sibling's row is not by itself a route. Rows now outlive routing on purpose - a base-alias row survives its
     * domain's proof lapsing - and a row written while a domain was verified outlives a claim revoked afterwards, so
     * taking every sibling row at face value would put a domain nobody currently proves into the Organization's
     * registered domains, which is the squat verification exists to refuse.
     */
    @Test
    void update_aSiblingsRowForADomainNobodyProvesAnyMoreIsNotAdvertised() {

        // given a sibling connection still holding a row for a domain whose claim has since been revoked
        when(emailDomainClaims.provedDomainsOf("default")).thenReturn(provedByRecord("kept.example"));
        when(routeRepository.findByOrganizationId("default"))
                .thenReturn(List.of(routeRow(9L, "lapsed.example", "default-sibling")));
        stubUpdatableConnection("acme-okta");

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("kept.example")));

        // then
        assertThat(lastBrokerSpec().organizationDomains()).containsExactly("kept.example");
    }

    private List<SsoConnectionDomainRecord> deletedRoutes() {

        var captor = ArgumentCaptor.<List<SsoConnectionDomainRecord>>captor();
        verify(routeRepository).deleteAll(captor.capture());
        return captor.getValue();
    }

    private void stubExistingRoutes(SsoConnectionDomainRecord... rows) {

        when(routeRepository.findBySsoConnectionId(1L)).thenReturn(List.of(rows));
    }

    private void stubUpdatableConnection(String alias) {

        when(repository.findByOrganizationIdAndId("default", 1L))
                .thenReturn(Optional.of(enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), alias)));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static SsoConnectionDomainRecord routeRow(Long connectionId, String domain, String alias) {

        return SsoConnectionDomainRecord.builder().ssoConnectionId(connectionId).organizationId("default")
                .domain(domain).keycloakIdpAlias(alias).build();
    }

    private static UpdateSsoConnectionRequest oidcUpdateRequest(String displayName, List<String> emailDomains) {

        return new UpdateSsoConnectionRequest(displayName, emailDomains, null, null, new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null));
    }

    private IdentityBrokerAdmin.BrokerConnectionSpec lastBrokerSpec() {

        var captor = ArgumentCaptor.forClass(IdentityBrokerAdmin.BrokerConnectionSpec.class);
        verify(identityBrokerAdmin).upsertConnection(captor.capture());
        return captor.getValue();
    }

    private void stubDraftThenEnabled(SsoProtocol protocol, String alias) {

        var draft = SsoConnectionRecord.builder().id(20L).organizationId("default").protocol(protocol)
                .displayName("Acme SAML").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias(alias).build();
        when(repository.save(any())).thenReturn(draft)
                .thenReturn(draft.toBuilder().status(SsoConnectionStatus.ENABLED).build());
    }

    private static String samlMetadataXml() {

        return """
                <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                      <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                    <SingleSignOnService
                        Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST" Location="https://idp.acme/saml/sso"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""";
    }

    @Test
    void create_oidcWithScopes_includesDefaultScopeInBrokerSpec() {

        // given - scopes is non-null/non-blank → defaultScope branch in buildProviderConfig
        var request = oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec",
                "openid profile email");
        var draft = SsoConnectionRecord.builder().id(30L).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName("Acme Okta").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-okta").build();
        var enabled = draft.toBuilder().status(SsoConnectionStatus.ENABLED).build();
        when(repository.save(any())).thenReturn(draft).thenReturn(enabled);

        // when
        var result = sut.create(request);

        // then - broker was called (defaultScope is included in the spec's providerConfig map)
        verify(identityBrokerAdmin).upsertConnection(any());
        assertThat(result.status()).isEqualTo(SsoConnectionStatus.ENABLED);
    }

    @Test
    void list_entityWithoutHealth_mapsToUnknown() {

        // given - pre-migration rows and test fixtures carry no health; toModel must not NPE
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationId("default")).thenReturn(List.of(entity));

        // when
        var result = sut.list();

        // then
        assertThat(result.get(0).health()).isEqualTo(SsoConnectionHealth.UNKNOWN);
        assertThat(result.get(0).healthDetail()).isNull();
        assertThat(result.get(0).healthCheckedAt()).isNull();
    }

    @Test
    void list_carriesTheStoredClientIdAndWhatWasSaidAboutTheSecret() {

        // given - the three columns the credentials panel reads; the secret itself is on no column at all
        var expiresAt = Instant.parse("2027-03-12T00:00:00Z");
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .providerClientId("client-1").oidcSecretExpiry(SecretExpiry.DATED).oidcSecretExpiresAt(expiresAt)
                .build();
        when(repository.findByOrganizationId("default")).thenReturn(List.of(entity));

        // when
        var result = sut.list();

        // then
        assertThat(result.get(0).providerClientId()).isEqualTo("client-1");
        assertThat(result.get(0).oidcSecretExpiry()).isEqualTo(SecretExpiry.DATED);
        assertThat(result.get(0).oidcSecretExpiresAt()).isEqualTo(expiresAt);
    }

    @Test
    void list_entityWithNullEmailDomains_returnsEmptyDomainList() {

        // given - entity with null emailDomains → toModel must return an empty domain list (not throw NPE)
        var entity = SsoConnectionRecord.builder().id(5L).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName("Acme Okta").status(SsoConnectionStatus.ENABLED).emailDomains(null)
                .keycloakIdpAlias("acme-okta").build();
        when(repository.findByOrganizationId("default")).thenReturn(List.of(entity));

        // when
        var result = sut.list();

        // then
        assertThat(result).hasSize(1);
        assertThat(result.get(0).emailDomains()).isEmpty();
    }

    // ── providerConfig protocol↔config alignment (Fix 1) ─────────────────────

    @Test
    void create_oidcProtocol_withSamlOnlyConfig_throwsValidationException() {

        // given - protocol OIDC but config only has samlMetadataXml, no oidc block
        var request = new CreateSsoConnectionRequest(SsoProtocol.OIDC, "Acme", List.of("acme.example"), null, null,
                new SsoProviderConfig(null, "<EntityDescriptor/>"));

        // when/then - must be 400-mapped exception, not NPE/500
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("OIDC");
        verify(repository, never()).save(any());
    }

    @Test
    void create_samlProtocol_withOidcOnlyConfig_throwsValidationException() {

        // given - protocol SAML but config only has oidc block, no samlMetadataXml
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://issuer", "cid", "sec", null), null));

        // when/then - must be 400-mapped exception, not NPE/500
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("SAML");
        verify(repository, never()).save(any());
    }

    @Test
    void create_samlWithoutMetadata_persistsDraftAndSkipsBroker() {

        // given - the admin defines the connection before Entra has produced any metadata XML
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"), null, null,
                new SsoProviderConfig(null, "  "));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);
        when(repository.save(captor.capture())).thenAnswer(i -> i.getArgument(0));

        // when
        var actual = sut.create(request);

        // then - stored as DRAFT, and the broker / re-key / tenant guard were never touched
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.DRAFT);
        assertThat(captor.getValue().getStatus()).isEqualTo(SsoConnectionStatus.DRAFT);
        assertThat(captor.getValue().getKeycloakIdpAlias()).startsWith("default-acme-saml-");
        verify(identityBrokerAdmin, never()).upsertConnection(any());
        verify(rekeyer, never()).rekeyTo(any(), any());
    }

    @Test
    void create_entraSamlDraft_storesTheTenantRawWithoutValidatingTheBinding() {

        // given - an Entra SAML draft carries the tenant from step 1, but has no metadata to bind it against yet
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme Entra", List.of("acme.example"),
                IdpProvider.ENTRA, TENANT, new SsoProviderConfig(null, null));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        var actual = sut.create(request);

        // then - tenant kept for later, provider ENTRA, still a draft, still no broker
        assertThat(actual.provider()).isEqualTo(IdpProvider.ENTRA);
        assertThat(actual.aadTenantId()).isEqualTo(TENANT);
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.DRAFT);
        verify(identityBrokerAdmin, never()).upsertConnection(any());
    }

    @Test
    void create_samlProtocol_withBothOidcAndSamlConfig_throwsValidationException() {

        // given - SAML protocol with both oidc block AND samlMetadataXml set (oidc must be absent for SAML)
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://issuer", "cid", "sec", null),
                        "<EntityDescriptor/>"));

        // when/then - samlMetadataXml is non-blank so the first check passes; the oidc-present check fires
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("SAML");
        verify(repository, never()).save(any());
    }

    @Test
    void update_oidcProtocol_withSamlOnlyConfig_throwsValidationException() {

        // given - existing entity is OIDC; update supplies SAML-only config
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        var request = new UpdateSsoConnectionRequest("Acme Okta", List.of("acme.example"), null, null,
                new SsoProviderConfig(null, "<EntityDescriptor/>"));

        // when/then
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("OIDC");
        verify(identityBrokerAdmin, never()).upsertConnection(any());
    }

    // ── generateAlias ─────────────────────────────────────────────────────────

    @Test
    void create_symbolOnlyDisplayName_yieldsNonEmptyAlias() {

        // given - displayName of only symbols produces an empty slug; the guard must fall back
        var oidcRequest = oidcRequest("!!!", List.of("acme.example"), "https://acme.okta.com", "cid", "sec");
        var captorEntity = ArgumentCaptor.forClass(SsoConnectionRecord.class);
        var draft = SsoConnectionRecord.builder().id(99L).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName("!!!").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("sso-fallback").build();
        var enabled = draft.toBuilder().status(SsoConnectionStatus.ENABLED).build();
        when(repository.save(captorEntity.capture())).thenReturn(draft).thenReturn(enabled);

        // when
        sut.create(oidcRequest);

        // then - the first save must carry a non-empty alias
        var firstSave = captorEntity.getAllValues().get(0);
        assertThat(firstSave.getKeycloakIdpAlias()).isNotBlank();
    }

    // ── health ────────────────────────────────────────────────────────────────

    @Test
    void create_stampsVerifiedHealthOnTheEnabledSave() {

        // given
        var oidcRequest = oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec");
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);
        var draft = SsoConnectionRecord.builder().id(10L).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName("Acme Okta").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-okta").build();
        var enabled = draft.toBuilder().status(SsoConnectionStatus.ENABLED).health(SsoConnectionHealth.HEALTHY).build();
        when(repository.save(captor.capture())).thenReturn(draft).thenReturn(enabled);

        // when
        sut.create(oidcRequest);

        // then - upsertConnection did not throw, so the ENABLED save records a verified connection
        var enabledSave = captor.getAllValues().get(1);
        assertThat(enabledSave.getHealth()).isEqualTo(SsoConnectionHealth.HEALTHY);
        assertThat(enabledSave.getHealthDetail()).isNull();
        assertThat(enabledSave.getHealthCheckedAt()).isNotNull();
    }

    @Test
    void verify_persistsAnUnhealthyResultWithoutTouchingStatus() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(identityBrokerAdmin.verifyConnection(any())).thenReturn(
                IdentityBrokerAdmin.ConnectionCheck.unhealthy("user profile attribute groups must be multivalued"));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);
        when(repository.save(captor.capture())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var result = sut.verify(1L);

        // then - health is diagnostic; an unhealthy connection still authenticates and stays ENABLED
        verify(gate).requirePermission(SsoAccess.WRITE);
        var saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(SsoConnectionStatus.ENABLED);
        assertThat(saved.getHealth()).isEqualTo(SsoConnectionHealth.UNHEALTHY);
        assertThat(saved.getHealthDetail()).contains("multivalued");
        assertThat(saved.getHealthCheckedAt()).isNotNull();
        assertThat(result.health()).isEqualTo(SsoConnectionHealth.UNHEALTHY);
        // consent is refreshed on every verify, not just the ENTRA-flavoured ones
        verify(consentAssembler).withConsent(any());
    }

    @Test
    void verify_aBrokerThatRefusesTheReadRecordsNoVerdict() {

        // given - Keycloak refusing the service-account token says nothing about the connection
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(identityBrokerAdmin.verifyConnection(any())).thenThrow(HttpClientErrorException
                .create(HttpStatus.UNAUTHORIZED, "Unauthorized", HttpHeaders.EMPTY, null, null));

        // when / then
        assertThatThrownBy(() -> sut.verify(1L)).isInstanceOf(HttpClientErrorException.Unauthorized.class);
        verify(repository, never()).save(any());
    }

    @Test
    void verify_healthyResultClearsTheDetail() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .health(SsoConnectionHealth.UNHEALTHY).healthDetail("stale failure").build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(identityBrokerAdmin.verifyConnection(any())).thenReturn(IdentityBrokerAdmin.ConnectionCheck.ok());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var result = sut.verify(1L);

        // then
        assertThat(result.health()).isEqualTo(SsoConnectionHealth.HEALTHY);
        assertThat(result.healthDetail()).isNull();
    }

    @Test
    void verify_notFound_throwsNotFoundException() {

        // given
        when(repository.findByOrganizationIdAndId("default", 99L)).thenReturn(Optional.empty());

        // when/then
        assertThatThrownBy(() -> sut.verify(99L)).isInstanceOf(NotFoundException.class);
    }

    // ── graph consent ────────────────────────────────────────────────────────

    @Test
    void checkGraphConsent_persistsTheVerdictReturnedByTheAssembler() {

        // given
        var entity = entraEntity(TENANT);
        var stamped = entity.toBuilder().graphConsent(GraphConsent.INCOMPLETE)
                .graphConsentDetail("not granted: ProfilePhoto.Read.All")
                .graphConsentCheckedAt(Instant.parse("2026-08-08T00:00:00Z")).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(consentAssembler.withConsent(entity)).thenReturn(stamped);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var result = sut.checkGraphConsent(1L);

        // then
        assertThat(result.graphConsent()).isEqualTo(GraphConsent.INCOMPLETE);
        assertThat(result.graphConsentDetail()).contains("ProfilePhoto.Read.All");
        assertThat(result.graphConsentCheckedAt()).isNotNull();
        verify(gate).requirePermission(SsoAccess.WRITE);
    }

    @Test
    void checkGraphConsent_worksOnADraftBecauseADraftAlreadyCarriesItsTenant() {

        // given - the Verify action is hidden for DRAFT, which is exactly when setup happens
        var draft = entraEntity(TENANT).toBuilder().status(SsoConnectionStatus.DRAFT).build();
        var stamped = draft.toBuilder().graphConsent(GraphConsent.ABSENT).graphConsentDetail("AADSTS700016").build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(draft));
        when(consentAssembler.withConsent(draft)).thenReturn(stamped);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when/then
        assertThat(sut.checkGraphConsent(1L).graphConsent()).isEqualTo(GraphConsent.ABSENT);
    }

    @Test
    void checkGraphConsent_delegatesToTheAssemblerAndPersistsItsResult() {

        // given - SsoConnectionService always delegates the ENTRA guard to EntraConsentAssembler; stubbed explicitly
        // here (rather than relying on setUp's pass-through) so the assertion below carries its own weight
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta");
        var stamped = entity.toBuilder().graphConsent(GraphConsent.UNKNOWN).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(consentAssembler.withConsent(entity)).thenReturn(stamped);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var result = sut.checkGraphConsent(1L);

        // then
        assertThat(result.graphConsent()).isEqualTo(GraphConsent.UNKNOWN);
        verify(consentAssembler).withConsent(entity);
    }

    @Test
    void checkGraphConsent_notFound_throwsNotFoundException() {

        // given
        when(repository.findByOrganizationIdAndId("default", 99L)).thenReturn(Optional.empty());

        // when/then
        assertThatThrownBy(() -> sut.checkGraphConsent(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void checkGraphConsent_forbidden_throwsForbiddenException() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);

        // when/then
        assertThatThrownBy(() -> sut.checkGraphConsent(1L)).isInstanceOf(ForbiddenException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void toModel_composesTheConsentUrlFromTheAssembler() {

        // given
        var entraEntity = entraEntity(TENANT);
        var genericEntity = enabledOidcEntity(2L, "Acme Okta", List.of("acme.example"), "acme-okta");
        when(consentAssembler.consentUrlOf(entraEntity))
                .thenReturn("https://login.microsoftonline.com/" + TENANT + "/adminconsent?client_id=app-client-id");
        when(repository.findByOrganizationId("default")).thenReturn(List.of(entraEntity, genericEntity));

        // when
        var connections = sut.list();

        // then - the second connection is left null by the default (unstubbed) mock answer
        assertThat(connections.get(0).graphConsentUrl())
                .isEqualTo("https://login.microsoftonline.com/" + TENANT + "/adminconsent?client_id=app-client-id");
        assertThat(connections.get(1).graphConsentUrl()).isNull();
    }

    // ── sign-in test ticket and verdict (roadmap 0047) ────────────────────────

    @Test
    void mintTestTicket_requiresIdpConnectionWrite() {

        // given
        doThrow(new ForbiddenException("no permission")).when(gate).requirePermission(SsoAccess.WRITE);

        // when / then - the gate runs before a credential is minted, not after
        assertThatThrownBy(() -> sut.mintTestTicket(7L, null)).isInstanceOf(ForbiddenException.class);
        verify(tickets, never()).mint(any(), any(), any());
    }

    /**
     * The ticket is minted against the caller's own Organization, never against an id in the request: which connection
     * a ticket authorises a verdict about is settled here, while somebody with {@code sso:write} is still signed in.
     */
    @Test
    void mintTestTicket_mintsForTheCallersOrganizationAndReturnsTheStoredExpiry() {

        // given
        var expiry = Instant.parse("2026-09-05T10:15:00Z");
        when(tickets.mint("default", 7L, null)).thenReturn(new ConnectionTestTickets.MintedTicket("axt_abc", expiry));

        // when
        var minted = sut.mintTestTicket(7L, null);

        // then
        assertThat(minted.ticket()).isEqualTo("axt_abc");
        assertThat(minted.expiresAt()).isEqualTo(expiry);
    }

    /** The alias travels from the row's button to the ticket untouched; the ticket decides whether it is real. */
    @Test
    void mintTestTicket_handsTheRouteAliasToTheTicket() {

        // given
        var expiry = Instant.parse("2026-09-09T10:15:00Z");
        when(tickets.mint("default", 7L, "acme-okta--acme-co-uk"))
                .thenReturn(new ConnectionTestTickets.MintedTicket("axt_route", expiry));

        // when
        var minted = sut.mintTestTicket(7L, "acme-okta--acme-co-uk");

        // then
        assertThat(minted.ticket()).isEqualTo("axt_route");
        assertThat(minted.expiresAt()).isEqualTo(expiry);
    }

    @Test
    void recordTestResult_spendsTheTicketAndRecordsTheVerdictAgainstTheConnectionItNamed() {

        // given
        var redeemed = new ConnectionTestTickets.RedeemedTicket("acme", 42L, "acme-entra");
        when(tickets.redeem("axt_abc")).thenReturn(Optional.of(redeemed));

        // when
        sut.recordTestResult("axt_abc", "eyJ-token", null);

        // then - the connection comes from the ticket, and no gate is consulted: the caller holds no standing at all
        verify(testVerdict).record(redeemed, "eyJ-token", null);
        verify(gate, never()).requirePermission(SsoAccess.WRITE);
    }

    @Test
    void recordTestResult_refusesAVerdictWhoseTicketIsSpent() {

        // given
        when(tickets.redeem("axt_spent")).thenReturn(Optional.empty());

        // when / then
        assertThatThrownBy(() -> sut.recordTestResult("axt_spent", "eyJ-token", null))
                .isInstanceOf(NotFoundException.class);
        verify(testVerdict, never()).record(any(), any(), any());
    }

    /**
     * The console reads the verdict as an outcome and a reason code, never as a message: the detail column is a
     * {@code ConnectionTestFailure} name, so the copy for it is written in the UI rather than by an identity provider.
     */
    @Test
    void toModel_carriesTheLastSignInTestVerdict() {

        // given
        var tested = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .lastTestOutcome(ConnectionTestOutcome.FAILED)
                .lastTestDetail(ConnectionTestFailure.SESSION_ALREADY_HELD)
                .lastTestAt(Instant.parse("2026-09-05T11:30:00Z")).build();
        when(repository.findByOrganizationId("default")).thenReturn(List.of(tested));

        // when
        var connection = sut.list().get(0);

        // then
        assertThat(connection.lastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED);
        assertThat(connection.lastTestDetail()).isEqualTo("SESSION_ALREADY_HELD");
        assertThat(connection.lastTestAt()).isEqualTo(Instant.parse("2026-09-05T11:30:00Z"));
    }

    /** Never tested is not the same as failed, and the console must be able to tell them apart. */
    @Test
    void toModel_leavesTheVerdictNullOnAConnectionNobodyHasTested() {

        // given
        when(repository.findByOrganizationId("default"))
                .thenReturn(List.of(enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta")));

        // when
        var connection = sut.list().get(0);

        // then
        assertThat(connection.lastTestOutcome()).isNull();
        assertThat(connection.lastTestAt()).isNull();
    }

    // ── the issuer check and the callback handover (login methods revamp, slice 2) ──

    @Test
    void create_oidc_stampsWhatTheIssuerCheckFound() {

        // given
        when(discovery.issuerAt("https://acme.okta.com")).thenReturn(Optional.of("https://acme.okta.com"));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut
                .create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec"));

        // then
        assertThat(actual.issuerReachable()).isTrue();
        assertThat(actual.issuerCheckedAt()).isEqualTo(Instant.parse("2026-09-05T09:00:00Z"));
    }

    /** The issuer is kept on the row so the check can be run again later without the administrator retyping it. */
    @Test
    void create_oidc_recordsTheIssuerItChecked() {

        // given
        when(discovery.issuerAt("https://acme.okta.com")).thenReturn(Optional.of("https://acme.okta.com"));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var captor = ArgumentCaptor.forClass(SsoConnectionRecord.class);

        // when
        sut.create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec"));

        // then
        verify(repository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).allMatch(saved -> "https://acme.okta.com".equals(saved.getOidcIssuer()));
    }

    @Test
    void create_oidc_aProviderThatDoesNotAnswerIsNotReachableRatherThanUnchecked() {

        // given
        when(discovery.issuerAt("https://acme.okta.com")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut
                .create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec"));

        // then
        assertThat(actual.issuerReachable()).isFalse();
        assertThat(actual.issuerCheckedAt()).isEqualTo(Instant.parse("2026-09-05T09:00:00Z"));
    }

    /**
     * A configuration write must never be lost because somebody else's server misbehaved. The port is written not to
     * throw for an unreachable provider, so reaching here at all means something worse went wrong - and the connection
     * still saves, with the verdict left at "never checked" rather than at a failure nothing established.
     */
    @Test
    void create_stillSavesWhenTheDiscoveryCallThrows() {

        // given
        when(discovery.issuerAt("https://acme.okta.com")).thenThrow(new IllegalStateException("client blew up"));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut
                .create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec"));

        // then
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.ENABLED);
        assertThat(actual.issuerReachable()).isNull();
        assertThat(actual.issuerCheckedAt()).isNull();
    }

    /** SAML asks nothing of the network: metadata that parsed is the answer, and it is the handover too. */
    @Test
    void create_saml_metadataThatParsedAnswersBothSteps() {

        // given
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut.create(new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                null, null, new SsoProviderConfig(null, samlMetadataXml())));

        // then
        assertThat(actual.issuerReachable()).isTrue();
        assertThat(actual.callbackHandedOver()).isTrue();
        verify(discovery, never()).issuerAt(any());
    }

    /**
     * A not-yet-supplied input is not a failed check. The console invites this exact state, so stamping it false made
     * every new SAML connection open on a red alert and a resume button pointing at the step before the remedy.
     */
    @Test
    void create_samlDraftWithNoMetadata_hasNeitherFact() {

        // given
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut.create(new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme SAML", List.of("acme.example"),
                null, null, new SsoProviderConfig(null, null)));

        // then
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.DRAFT);
        assertThat(actual.issuerReachable()).isNull();
        assertThat(actual.callbackHandedOver()).isFalse();
    }

    @Test
    void update_oidc_rechecksTheIssuerItWasGiven() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .issuerReachable(false).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(discovery.issuerAt("https://acme.okta.com")).thenReturn(Optional.of("https://acme.okta.com"));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("acme.example")));

        // then
        assertThat(actual.issuerReachable()).isTrue();
    }

    /**
     * An update that takes the metadata away must take both ticks that rested on it away too. Leaving them would have
     * the row asserting a checked issuer and a completed handover for a document the connection no longer holds, which
     * is the exact lie the derivation exists to stop telling.
     *
     * <p>
     * The row is DISABLED rather than ENABLED, and that is the point as much as the ticks are.
     * {@code LiveConnectionGuard#requireSomethingToBrokerFrom} refuses this exact body over an ENABLED row - proved in
     * {@code update_aSamlBodyCarryingNoMetadataOverALiveConnection_isRefusedRatherThanDemotingIt} - and refuses nothing
     * else, so this is also what pins that narrowness: widening the refusal to "not DRAFT" would fail here rather than
     * pass unnoticed. Nothing writes DISABLED to any row today, which is why it is the status that can still be
     * carrying a {@code samlSsoUrl} into this branch.
     */
    @Test
    void update_samlClearingTheMetadataOfAConnectionThatIsNotLiveDropsBothFactsThatRestedOnIt() {

        // given
        var entity = SsoConnectionRecord.builder().id(1L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").status(SsoConnectionStatus.DISABLED).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-saml").samlSsoUrl("https://idp.acme/saml/sso")
                .samlTrustRoot(SamlTrustRoot.PASTED_CERTIFICATE).issuerReachable(true)
                .issuerCheckedAt(Instant.parse("2026-08-01T00:00:00Z")).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut.update(1L, new UpdateSsoConnectionRequest("Acme SAML", List.of("acme.example"), null, null,
                new SsoProviderConfig(null, null)));

        // then
        assertThat(actual.status()).isEqualTo(SsoConnectionStatus.DRAFT);
        assertThat(actual.issuerReachable()).isFalse();
        assertThat(actual.callbackHandedOver()).isFalse();
        // the trust root goes with them: this save hands Keycloak nothing, so the row stops claiming which keys it
        // rests on rather than carrying forward one an earlier save put there
        assertThat(lastSavedRow().getSamlTrustRoot()).isNull();
    }

    @Test
    void checkIssuer_requiresIdpConnectionWrite() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);

        // when/then
        assertThatThrownBy(() -> sut.checkIssuer(1L)).isInstanceOf(ForbiddenException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void checkIssuer_anotherOrganizationsConnection_throwsNotFoundException() {

        // given
        when(repository.findByOrganizationIdAndId("default", 99L)).thenReturn(Optional.empty());

        // when/then
        assertThatThrownBy(() -> sut.checkIssuer(99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void checkIssuer_persistsTheRefreshedVerdict() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .oidcIssuer("https://acme.okta.com").issuerReachable(false).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(discovery.issuerAt("https://acme.okta.com")).thenReturn(Optional.of("https://acme.okta.com"));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut.checkIssuer(1L);

        // then
        assertThat(actual.issuerReachable()).isTrue();
        assertThat(actual.issuerCheckedAt()).isEqualTo(Instant.parse("2026-09-05T09:00:00Z"));
        verify(gate).requirePermission(SsoAccess.WRITE);
    }

    /**
     * A row written before the issuer was kept on it has nothing to ask about, so the button learns nothing and must
     * leave the stored verdict alone rather than write a failure it never observed.
     */
    @Test
    void checkIssuer_aConnectionWithNoIssuerRecordedKeepsWhateverItHad() {

        // given
        var entity = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .issuerReachable(true).issuerCheckedAt(Instant.parse("2026-08-01T00:00:00Z")).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // when
        var actual = sut.checkIssuer(1L);

        // then
        assertThat(actual.issuerReachable()).isTrue();
        assertThat(actual.issuerCheckedAt()).isEqualTo(Instant.parse("2026-08-01T00:00:00Z"));
    }

    /** An acknowledgement on an OIDC row says nothing about SAML, whose handover is the metadata and only that. */
    @Test
    void list_samlHandoverIgnoresTheAcknowledgementStamp() {

        // given
        var entity = SsoConnectionRecord.builder().id(1L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").status(SsoConnectionStatus.DRAFT).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-saml").callbackAcknowledgedAt(Instant.parse("2026-09-05T09:00:00Z")).build();
        when(repository.findByOrganizationId("default")).thenReturn(List.of(entity));

        // when
        var actual = sut.list().get(0);

        // then
        assertThat(actual.callbackHandedOver()).isFalse();
    }

    @Test
    void one_carriesTheStoredIssuerVerdictThrough() {

        // given
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(
                Optional.of(enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                        .issuerReachable(true).issuerCheckedAt(Instant.parse("2026-08-01T00:00:00Z")).build()));

        // when
        var actual = sut.one(1L);

        // then
        assertThat(actual.issuerReachable()).isTrue();
        assertThat(actual.issuerCheckedAt()).isEqualTo(Instant.parse("2026-08-01T00:00:00Z"));
    }

    /**
     * Mirrors {@link #one_carriesTheStoredIssuerVerdictThrough} for the metadata freshness triad this slice adds to
     * {@code toModel}. The record is a 28-component positional constructor, so a future argument inserted in the wrong
     * position compiles cleanly and silently swaps two fields - JaCoCo stays green either way, because {@code toModel}
     * runs on nearly every test in this class. Only an assertion on the actual values catches it, which is why
     * {@code metadataCheckedAt} (never exposed on the record) is stamped with a value distinct from
     * {@code metadataConfirmedAt}: a swap between the two would otherwise pass unnoticed.
     */
    @Test
    void one_carriesTheStoredMetadataFreshnessThrough() {

        // given
        var confirmed = Instant.parse("2026-08-15T00:00:00Z");
        var entity = SsoConnectionRecord.builder().id(1L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").status(SsoConnectionStatus.ENABLED).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-saml").samlMetadataUrl("https://idp.acme/metadata").metadataReachable(false)
                .metadataCheckedAt(Instant.parse("2026-09-05T09:00:00Z")).metadataConfirmedAt(confirmed).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(entity));

        // when
        var actual = sut.one(1L);

        // then
        assertThat(actual.samlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(actual.metadataReachable()).isFalse();
        assertThat(actual.metadataConfirmedAt()).isEqualTo(confirmed);
    }

    /** Null is "never checked" and must survive as null - the console renders a different thing for it than false. */
    @Test
    void one_anUncheckedConnectionReportsNullRatherThanFalse() {

        // given
        when(repository.findByOrganizationIdAndId("default", 1L))
                .thenReturn(Optional.of(enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta")));

        // when
        var actual = sut.one(1L);

        // then
        assertThat(actual.issuerReachable()).isNull();
        assertThat(actual.issuerCheckedAt()).isNull();
    }

    // ── the client secret and when it expires ─────────────────────────────────

    private static final Instant EXPIRES_AT = Instant.parse("2027-03-12T00:00:00Z");

    /**
     * The client id is not a credential. It rides in every authorization URL the browser is sent to and sits on the
     * provider's own overview screen, so the console can show which registration a connection federates without asking
     * an administrator to look it up somewhere else.
     */
    @Test
    void create_oidc_persistsTheClientIdBecauseItIsNotASecret() {

        // given
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "client-1", "sec"));

        // then
        assertThat(firstSavedRow().getProviderClientId()).isEqualTo("client-1");
    }

    /**
     * The other half of the credential never reaches a column. Asserted over the whole row rather than field by field,
     * so a column added later that quietly carried the secret would fail this too.
     */
    @Test
    void create_oidc_neverPersistsTheSecretItself() {

        // given
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "s3cret"));

        // then
        assertThat(firstSavedRow()).asString().doesNotContain("s3cret");
    }

    @Test
    void create_oidc_recordsAStatedExpiry() {

        // given
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(expiringOidcRequest(SecretExpiry.DATED, EXPIRES_AT));

        // then
        assertThat(firstSavedRow())
                .extracting(SsoConnectionRecord::getOidcSecretExpiry, SsoConnectionRecord::getOidcSecretExpiresAt)
                .containsExactly(SecretExpiry.DATED, EXPIRES_AT);
    }

    /**
     * A settled answer, not a gap. A provider whose secrets do not expire has to be distinguishable from one nobody has
     * said anything about, or the warning a later slice raises fires on the first and stays silent on the second.
     */
    @Test
    void create_oidc_recordsASecretThatNeverExpires() {

        // given
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(expiringOidcRequest(SecretExpiry.NEVER_EXPIRES, null));

        // then
        assertThat(firstSavedRow())
                .extracting(SsoConnectionRecord::getOidcSecretExpiry, SsoConnectionRecord::getOidcSecretExpiresAt)
                .containsExactly(SecretExpiry.NEVER_EXPIRES, null);
    }

    /**
     * Nothing stated is the honest answer, and it is a state rather than a null.
     *
     * <p>
     * <strong>This pins the create contract, not the write.</strong> On a create the entity is built from scratch and
     * {@link SsoConnectionRecord}'s own {@code @Builder.Default} is already {@code UNKNOWN}, so the assertion below is
     * satisfied whether or not {@code OidcCredentialSource} writes the state at all. It cannot be strengthened at this
     * level: no create can distinguish the two, because there is no prior value for a write to have replaced. What
     * proves the write is {@code update_replacingTheSecretWithoutRestatingTheExpiry_forgetsTheOldDate}, where the
     * stored row carries {@code DATED} and only a real write can bring it back to {@code UNKNOWN}.
     */
    @Test
    void create_oidc_withNothingStatedAboutTheSecret_recordsUnknown() {

        // given
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(oidcRequest("Acme Okta", List.of("acme.example"), "https://acme.okta.com", "cid", "sec"));

        // then
        assertThat(firstSavedRow())
                .extracting(SsoConnectionRecord::getOidcSecretExpiry, SsoConnectionRecord::getOidcSecretExpiresAt)
                .containsExactly(SecretExpiry.UNKNOWN, null);
    }

    /**
     * The issuer of an Entra connection is derived, and that rewrite rebuilds the OIDC block. What the body said about
     * the secret has to survive it, or the one vendor whose secrets always expire is the one that records nothing.
     */
    @Test
    void create_entra_keepsTheStatedExpiryAcrossTheDerivedIssuer() {

        // given
        var request = new CreateSsoConnectionRequest(SsoProtocol.OIDC, "Acme Entra", List.of("acme.example"),
                IdpProvider.ENTRA, TENANT,
                new SsoProviderConfig(
                        new SsoProviderConfig.OidcConfig(null, "cid", "sec", null, SecretExpiry.DATED, EXPIRES_AT),
                        null));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.create(request);

        // then
        assertThat(firstSavedRow())
                .extracting(SsoConnectionRecord::getOidcSecretExpiry, SsoConnectionRecord::getOidcSecretExpiresAt)
                .containsExactly(SecretExpiry.DATED, EXPIRES_AT);
    }

    /**
     * The row must never claim a date for a credential it no longer holds. Every OIDC write replaces the secret, so a
     * write that restates no date has replaced the credential the old date described and knows nothing about its
     * successor.
     */
    @Test
    void update_replacingTheSecretWithoutRestatingTheExpiry_forgetsTheOldDate() {

        // given
        var stored = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .oidcSecretExpiry(SecretExpiry.DATED).oidcSecretExpiresAt(EXPIRES_AT).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(stored));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.update(1L, oidcUpdateRequest("Acme Okta", List.of("acme.example")));

        // then
        assertThat(firstSavedRow())
                .extracting(SsoConnectionRecord::getOidcSecretExpiry, SsoConnectionRecord::getOidcSecretExpiresAt)
                .containsExactly(SecretExpiry.UNKNOWN, null);
    }

    /**
     * The clear is unconditional on this path, not conditional on the date having changed: every OIDC write replaces
     * the secret, so even a write that restates the very same date has replaced a credential the old warning state
     * described nothing about. Left uncleared, a rotation that happens to land on the same expiry date a colleague
     * already typed once before would keep both warnings disarmed for a credential nobody has actually rearmed.
     */
    @Test
    void update_restatingTheSameExpiry_stillClearsAnyStandingWarning() {

        // given
        var stored = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .oidcSecretExpiry(SecretExpiry.DATED).oidcSecretExpiresAt(EXPIRES_AT).expiryWarnedThresholdDays(30)
                .build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(stored));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var request = new UpdateSsoConnectionRequest("Acme Okta", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null,
                        SecretExpiry.DATED, EXPIRES_AT), null));

        // when
        sut.update(1L, request);

        // then
        assertThat(firstSavedRow().getExpiryWarnedThresholdDays()).isNull();
    }

    /**
     * The other side of that pair, and the two pull in opposite directions. An edit that never touches the credential
     * must leave its expiry exactly as it was: forgetting it on a rename would silently disarm the warning a later
     * slice raises.
     */
    @Test
    void updateDetails_leavingTheSecretAlone_leavesItsExpiryAlone() {

        // given
        var stored = enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta").toBuilder()
                .oidcSecretExpiry(SecretExpiry.DATED).oidcSecretExpiresAt(EXPIRES_AT).build();
        when(repository.findByOrganizationIdAndId("default", 1L)).thenReturn(Optional.of(stored));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        // when
        sut.updateDetails(1L, new UpdateConnectionDetailsRequest("Acme Renamed", List.of("acme.example")));

        // then
        assertThat(firstSavedRow())
                .extracting(SsoConnectionRecord::getOidcSecretExpiry, SsoConnectionRecord::getOidcSecretExpiresAt)
                .containsExactly(SecretExpiry.DATED, EXPIRES_AT);
    }

    /**
     * Refused at the service rather than left to the database CHECK, which would surface the same disagreement as an
     * integrity violation naming a constraint instead of a field.
     */
    @Test
    void create_datedWithNoDate_throwsValidationException() {

        // when/then
        var request = expiringOidcRequest(SecretExpiry.DATED, null);
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_SECRET_EXPIRY_INVALID")
                .hasMessageContaining("secretExpiresAt");
        verify(repository, never()).save(any());
    }

    @Test
    void create_aDateWithoutDated_throwsValidationException() {

        // when/then
        var request = expiringOidcRequest(SecretExpiry.NEVER_EXPIRES, EXPIRES_AT);
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_SECRET_EXPIRY_INVALID").hasMessageContaining("DATED");
        verify(repository, never()).save(any());
    }

    /**
     * The same refusal on the other write path. It is the same static rule, but {@code update} is what the Connect step
     * re-drives and what the console reaches first, and nothing but a test at this level says the call is wired into
     * both paths rather than only into {@code create}.
     */
    @Test
    void update_datedWithNoDate_throwsValidationException() {

        // given
        when(repository.findByOrganizationIdAndId("default", 1L))
                .thenReturn(Optional.of(enabledOidcEntity(1L, "Acme Okta", List.of("acme.example"), "acme-okta")));

        // when/then
        var request = new UpdateSsoConnectionRequest("Acme Okta", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null,
                        SecretExpiry.DATED, null), null));
        assertThatThrownBy(() -> sut.update(1L, request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_SECRET_EXPIRY_INVALID")
                .hasMessageContaining("secretExpiresAt");
        verify(repository, never()).save(any());
    }

    /** A date with no state at all is the same contradiction, arriving through the field the caller did omit. */
    @Test
    void create_aDateWithNoExpiryStatedAtAll_throwsValidationException() {

        // when/then
        var request = expiringOidcRequest(null, EXPIRES_AT);
        assertThatThrownBy(() -> sut.create(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_SECRET_EXPIRY_INVALID").hasMessageContaining("DATED");
        verify(repository, never()).save(any());
    }

    private static CreateSsoConnectionRequest expiringOidcRequest(SecretExpiry expiry, Instant expiresAt) {

        return new CreateSsoConnectionRequest(SsoProtocol.OIDC, "Acme Okta", List.of("acme.example"), null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null,
                        expiry, expiresAt), null));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private static final String TENANT = "11111111-2222-3333-4444-555555555555";

    private static final String VICTIM_TENANT = "77777777-7777-7777-7777-777777777777";

    private static String boundIssuer(String tenant) {

        return "https://login.microsoftonline.com/" + tenant + "/v2.0";
    }

    private static SsoConnectionRecord entraEntity(String tenant) {

        return enabledOidcEntity(1L, "Acme Entra", List.of("acme.example"), "acme-entra").toBuilder()
                .provider(IdpProvider.ENTRA).aadTenantId(tenant).build();
    }

    /**
     * An Entra create body as the console now sends one: a directory id and a credential, and no issuer anywhere. Where
     * the connection logs in is derived from the directory id, so there is no second field to get wrong.
     */
    private static CreateSsoConnectionRequest entraOidcRequest(String aadTenantId) {

        return entraOidcRequest(aadTenantId, null);
    }

    private static CreateSsoConnectionRequest entraOidcRequest(String aadTenantId, String issuer) {

        return new CreateSsoConnectionRequest(SsoProtocol.OIDC, "Acme Entra", List.of("acme.example"),
                IdpProvider.ENTRA, aadTenantId,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig(issuer, "cid", "sec", null), null));
    }

    /** An Entra update body, carrying the credential and no issuer, for whatever pairing the caller is exercising. */
    private static UpdateSsoConnectionRequest entraUpdateRequest(String displayName, IdpProvider provider,
            String aadTenantId) {

        return new UpdateSsoConnectionRequest(displayName, List.of("acme.example"), provider, aadTenantId,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig(null, "cid", "sec", null), null));
    }

    private static CreateSsoConnectionRequest entraSamlRequest(String aadTenantId, String metadataXml) {

        return new CreateSsoConnectionRequest(SsoProtocol.SAML, "Acme Entra SAML", List.of("acme.example"),
                IdpProvider.ENTRA, aadTenantId, new SsoProviderConfig(null, metadataXml));
    }

    private static String entraSamlMetadata(String tenant) {

        return samlMetadata("https://sts.windows.net/" + tenant + "/",
                "https://login.microsoftonline.com/" + tenant + "/saml2");
    }

    private static String samlMetadata(String entityId, String ssoUrl) {

        return """
                <EntityDescriptor entityID="%s" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                      <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                    <SingleSignOnService
                        Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST" Location="%s"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""".formatted(entityId, ssoUrl);
    }

    private static SsoConnectionRecord enabledOidcEntity(Long id, String displayName, List<String> emailDomains,
            String alias) {

        return SsoConnectionRecord.builder().id(id).organizationId("default").protocol(SsoProtocol.OIDC)
                .displayName(displayName).status(SsoConnectionStatus.ENABLED).emailDomains(emailDomains)
                .keycloakIdpAlias(alias).build();
    }

    private static CreateSsoConnectionRequest oidcRequest(String displayName, List<String> emailDomains, String issuer,
            String clientId, String clientSecret) {

        return oidcRequest(displayName, emailDomains, issuer, clientId, clientSecret, null);
    }

    private static CreateSsoConnectionRequest oidcRequest(String displayName, List<String> emailDomains, String issuer,
            String clientId, String clientSecret, String scopes) {

        return new CreateSsoConnectionRequest(SsoProtocol.OIDC, displayName, emailDomains, null, null,
                new SsoProviderConfig(new SsoProviderConfig.OidcConfig(issuer, clientId, clientSecret, scopes), null));
    }

    private static List<ProvedDomain> provedByRecord(String... domains) {
        return Stream.of(domains).map(ProvedDomain::byRecord).toList();
    }
}
