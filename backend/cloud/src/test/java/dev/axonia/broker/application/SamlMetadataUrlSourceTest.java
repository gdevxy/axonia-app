package dev.axonia.broker.application;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.application.SamlMetadataUrlSource.SamlMetadataRequest;
import dev.axonia.broker.application.port.out.SamlMetadataDocuments;
import dev.axonia.broker.domain.EntraFederationMetadataUrl;
import dev.axonia.broker.domain.OidcIssuerSource;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Where a SAML connection's metadata is published, and what a write is allowed to believe about it.
 *
 * <p>
 * The refusals below are the load-bearing cases. Keycloak, not axonia, fetches a stored descriptor URL, and it does so
 * from inside the private network where no outbound guard sees the request, so this write-path shape check is the only
 * control a supplied URL ever gets.
 */
@MockitoSettings
class SamlMetadataUrlSourceTest {

    private static final String DIRECTORY = "11111111-1111-1111-1111-111111111111";
    private static final String APPLICATION = "22222222-2222-2222-2222-222222222222";
    private static final String ENTRA_URL = "https://login.microsoftonline.com/" + DIRECTORY
            + "/federationmetadata/2007-06/federationmetadata.xml?appid=" + APPLICATION;

    private static final String DOCUMENT = "<EntityDescriptor/>";
    private static final String PUBLISHED = "<EntityDescriptor published=\"true\"/>";

    @Mock
    private SamlMetadataDocuments metadataSource;

    private SamlMetadataUrlSource source() {

        return new SamlMetadataUrlSource(metadataSource);
    }

    private static SamlMetadataRequest.SamlMetadataRequestBuilder genericSaml() {

        return SamlMetadataRequest.builder().provider(IdpProvider.GENERIC_SAML).protocol(SsoProtocol.SAML);
    }

    private static SamlMetadataRequest.SamlMetadataRequestBuilder entraSaml() {

        return SamlMetadataRequest.builder().provider(IdpProvider.ENTRA).protocol(SsoProtocol.SAML)
                .aadTenantId(DIRECTORY);
    }

    // ── a supplied URL ────────────────────────────────────────────────────────

    @Test
    void aSuppliedUrlIsFetchedAndTheDocumentItPublishedIsCarriedForward() {

        // given
        when(metadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.of(DOCUMENT));

        // when
        var resolved = source().resolvedInto(
                genericSaml().config(new SsoProviderConfig(null, null, "https://idp.acme/metadata", null)).build());

        // then - the document is where the mapper reads idpEntityId and singleSignOnServiceUrl from
        assertThat(resolved.config().samlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(resolved.metadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(resolved.config().samlMetadataXml()).isEqualTo(DOCUMENT);
        assertThat(resolved.descriptorAnswered()).isTrue();
    }

    /**
     * A write must never fail because a customer's provider was unreachable, which is the rule V89 already states for
     * {@code issuer_reachable}. The URL is kept, and with no entity id and no SSO destination to give Keycloak the
     * connection is a draft rather than a brokered lie.
     */
    @Test
    void aUrlThatAnswersNothingIsStillStoredAndLeavesTheConnectionADraft() {

        // given
        when(metadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.empty());

        // when
        var resolved = source().resolvedInto(
                genericSaml().config(new SsoProviderConfig(null, null, "https://idp.acme/metadata", null)).build());

        // then - the row keeps the address, and Keycloak is told nothing about it
        assertThat(resolved.metadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(resolved.config().samlMetadataUrl()).isNull();
        assertThat(resolved.descriptorAnswered()).isFalse();
        assertThat(SsoProviderConfigMapper.isSamlDraft(SsoProtocol.SAML, resolved.config())).isTrue();
    }

    /**
     * A pasted document must not short-circuit the fetch. Doing so is what would hand Keycloak an address axonia never
     * contacted while discarding the certificates the paste carries, and paste-plus-URL is the ordinary shape of an
     * Entra SAML connection rather than an exotic one.
     */
    @Test
    void aPastedDocumentDoesNotStopTheUrlBeingDereferenced() {

        // given - both arrive, and the URL answers
        when(metadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.of(PUBLISHED));

        // when
        var resolved = source().resolvedInto(
                genericSaml().config(new SsoProviderConfig(null, DOCUMENT, "https://idp.acme/metadata", null)).build());

        // then - what the URL serves wins, because it is the document Keycloak itself will read
        assertThat(resolved.config().samlMetadataXml()).isEqualTo(PUBLISHED);
        assertThat(resolved.config().samlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(resolved.descriptorAnswered()).isTrue();
    }

    /**
     * The case the whole correction is about. A URL that answered nothing is stored but never handed to Keycloak, so
     * the connection goes on validating assertions against the certificates its pasted document carries instead of
     * being pointed at an address nothing has ever reached.
     */
    @Test
    void aPasteSurvivesAUrlThatAnsweredNothingAndKeycloakIsNeverPointedAtIt() {

        // given
        when(metadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.empty());

        // when
        var resolved = source().resolvedInto(
                genericSaml().config(new SsoProviderConfig(null, DOCUMENT, "https://idp.acme/metadata", null)).build());

        // then
        assertThat(resolved.config().samlMetadataXml()).isEqualTo(DOCUMENT);
        assertThat(resolved.config().samlMetadataUrl()).isNull();
        assertThat(resolved.metadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(resolved.descriptorAnswered()).isFalse();
    }

    @Test
    void aConnectionSupplyingNoUrlAsksNothing() {

        // when
        var resolved = source().resolvedInto(genericSaml().config(new SsoProviderConfig(null, DOCUMENT)).build());

        // then - nothing was asked, which is what leaves the freshness columns null one layer up
        assertThat(resolved.config().samlMetadataUrl()).isNull();
        assertThat(resolved.metadataUrl()).isNull();
        assertThat(resolved.descriptorAnswered()).isFalse();
        verify(metadataSource, never()).fetchUsableDocument(anyString());
    }

    /**
     * The console restates the URL on no body at all: {@code ConnectHandback} posts {@code providerConfig: {
     * samlMetadataXml }} and nothing else, so without the stored fallback every pasted document would wipe the
     * descriptor URL and all three freshness columns with it.
     */
    @Test
    void aPasteThatDoesNotRestateTheUrlKeepsTheOneTheRowAlreadyHolds() {

        // given - the exact body the console sends over an existing descriptor-URL connection
        when(metadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.of(PUBLISHED));

        // when
        var resolved = source().resolvedInto(genericSaml().storedMetadataUrl("https://idp.acme/metadata")
                .config(new SsoProviderConfig(null, DOCUMENT)).build());

        // then
        assertThat(resolved.metadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(resolved.config().samlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(resolved.descriptorAnswered()).isTrue();
    }

    @Test
    void aSuppliedUrlWinsOverTheStoredOne() {

        // given
        when(metadataSource.fetchUsableDocument("https://idp.acme/new")).thenReturn(Optional.of(PUBLISHED));

        // when
        var resolved = source().resolvedInto(genericSaml().storedMetadataUrl("https://idp.acme/old")
                .config(new SsoProviderConfig(null, DOCUMENT, "https://idp.acme/new", null)).build());

        // then
        assertThat(resolved.metadataUrl()).isEqualTo("https://idp.acme/new");
    }

    // ── a transient outage must not end a rotation ────────────────────────────

    /**
     * The permanent-downgrade case. {@code upsertConnection} replaces Keycloak's configuration wholesale, so a save
     * that omits the two descriptor keys removes them; a rotating connection saved for an unrelated reason while the
     * customer's endpoint happened to be down would fall back to the pasted certificate and never recover, because the
     * next day's sweep confirms the URL and every readout then reports healthy.
     */
    @Test
    void aUrlAlreadyConfirmedOnceStaysOnTheBrokerConfigThroughAFetchThatFails() {

        // given - the row has confirmed this exact URL before, and today's fetch answers nothing
        when(metadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.empty());

        // when
        var resolved = source().resolvedInto(genericSaml().storedMetadataUrl("https://idp.acme/metadata")
                .storedMetadataConfirmedAt(Instant.parse("2026-09-01T00:00:00Z"))
                .config(new SsoProviderConfig(null, DOCUMENT)).build());

        // then - Keycloak goes on fetching its own certificates, and the outage is still recorded honestly
        assertThat(resolved.config().samlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
        assertThat(resolved.descriptorAnswered()).isFalse();
    }

    /** A URL nothing has ever reached still falls back to the certificates the paste carries. */
    @Test
    void aUrlWithNoStoredConfirmationStillFallsBackToThePastedCertificates() {

        // given
        when(metadataSource.fetchUsableDocument("https://idp.acme/metadata")).thenReturn(Optional.empty());

        // when
        var resolved = source().resolvedInto(genericSaml().storedMetadataUrl("https://idp.acme/metadata")
                .config(new SsoProviderConfig(null, DOCUMENT)).build());

        // then
        assertThat(resolved.config().samlMetadataUrl()).isNull();
    }

    /** A confirmation belongs to the address it was recorded for. A repoint has to earn its own. */
    @Test
    void aConfirmationOfAnotherUrlDoesNotArmTheOneTheWriteIsPointingAt() {

        // given
        when(metadataSource.fetchUsableDocument("https://idp.acme/new")).thenReturn(Optional.empty());

        // when
        var resolved = source().resolvedInto(genericSaml().storedMetadataUrl("https://idp.acme/old")
                .storedMetadataConfirmedAt(Instant.parse("2026-09-01T00:00:00Z"))
                .config(new SsoProviderConfig(null, DOCUMENT, "https://idp.acme/new", null)).build());

        // then
        assertThat(resolved.config().samlMetadataUrl()).isNull();
        assertThat(resolved.metadataUrl()).isEqualTo("https://idp.acme/new");
    }

    // ── the refusals a supplied URL meets ─────────────────────────────────────

    /**
     * The mirror image of {@link #anEntraConnectionRefusesASuppliedUrl}. An application id names a registration in a
     * Microsoft directory, so it means nothing on a vendor that publishes its own address, and it is a public API
     * field: dropping it silently would let an administrator believe they had recorded one.
     */
    @Test
    void aGenericSamlConnectionRefusesASuppliedApplicationId() {

        var request = genericSaml()
                .config(new SsoProviderConfig(null, DOCUMENT, "https://idp.acme/metadata", APPLICATION)).build();

        assertThatThrownBy(() -> source().resolvedInto(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining("samlApplicationId");
    }

    @Test
    void aPlainHttpUrlIsRefused() {

        assertThatThrownBy(() -> resolveSuppliedUrl("http://idp.acme/metadata")).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_METADATA_URL_INVALID").hasMessageContaining("https");
    }

    @Test
    void aUrlCarryingUserinfoIsRefused() {

        assertThatThrownBy(() -> resolveSuppliedUrl("https://user:pass@idp.acme/metadata"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("userinfo");
    }

    /**
     * The request-forgery case. Keycloak would fetch this from inside the private network, so nothing downstream
     * refuses it and the shape check here is the whole control.
     */
    @Test
    void aUrlPointingAtLoopbackIsRefused() {

        assertThatThrownBy(() -> resolveSuppliedUrl("https://127.0.0.1/metadata"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("publicly reachable");
    }

    private void resolveSuppliedUrl(String url) {

        source().resolvedInto(genericSaml().config(new SsoProviderConfig(null, DOCUMENT, url, null)).build());
    }

    // ── Entra derives, and refuses to be told ─────────────────────────────────

    @Test
    void anEntraConnectionDerivesTheAppScopedUrlFromTheDirectoryAndTheApplication() {

        // when
        var resolved = source()
                .resolvedInto(entraSaml().config(new SsoProviderConfig(null, DOCUMENT, null, APPLICATION)).build());

        // then - derived and asked; the mock answers nothing, so only the recorded address is asserted here
        assertThat(resolved.metadataUrl()).isEqualTo(ENTRA_URL);
        assertThat(resolved.config().samlApplicationId()).isEqualTo(APPLICATION);
    }

    /**
     * Refused rather than overwritten, exactly as {@link OidcIssuerSource} refuses a supplied issuer: silently
     * replacing a value the caller sent would let an administrator believe they had pointed the connection somewhere
     * they had not.
     */
    @Test
    void anEntraConnectionRefusesASuppliedUrl() {

        var request = entraSaml()
                .config(new SsoProviderConfig(null, DOCUMENT, "https://idp.acme/metadata", APPLICATION)).build();

        assertThatThrownBy(() -> source().resolvedInto(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH").hasMessageContaining("samlMetadataUrl");
    }

    @Test
    void anEntraConnectionWithNoApplicationIdKeepsWorkingFromItsPastedDocument() {

        // when
        var resolved = source().resolvedInto(entraSaml().config(new SsoProviderConfig(null, DOCUMENT)).build());

        // then
        assertThat(resolved.metadataUrl()).isNull();
        assertThat(resolved.config().samlMetadataXml()).isEqualTo(DOCUMENT);
    }

    @Test
    void anEntraConnectionWithNoDirectoryHasNothingToDeriveFrom() {

        // when
        var resolved = source().resolvedInto(SamlMetadataRequest.builder().provider(IdpProvider.ENTRA)
                .protocol(SsoProtocol.SAML).config(new SsoProviderConfig(null, DOCUMENT, null, APPLICATION)).build());

        // then
        assertThat(resolved.metadataUrl()).isNull();
    }

    /**
     * Both identifiers are interpolated into a path and a query, which is the reason {@link EntraFederationMetadataUrl}
     * checks them at all. A value that is not a GUID is the caller's error and is reported as one rather than reaching
     * the caller as a 500.
     */
    @Test
    void anApplicationIdThatIsNotAGuidIsRefused() {

        var request = entraSaml().config(new SsoProviderConfig(null, DOCUMENT, null, "../../evil")).build();

        assertThatThrownBy(() -> source().resolvedInto(request)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_METADATA_URL_INVALID").hasMessageContaining("GUID");
    }

    /**
     * An update that restates neither field keeps the address it had. Without the fallback the URL would be lost on
     * every edit that did not retype the application id, which is every rename.
     */
    @Test
    void anUpdateThatRestatesNothingDerivesFromTheStoredApplicationId() {

        // when
        var resolved = source().resolvedInto(
                entraSaml().storedApplicationId(APPLICATION).config(new SsoProviderConfig(null, DOCUMENT)).build());

        // then
        assertThat(resolved.metadataUrl()).isEqualTo(ENTRA_URL);
    }

    // ── every other protocol ──────────────────────────────────────────────────

    /**
     * This class is the sole author of both fields, so an OIDC write clears them. An application id reaching
     * {@code provider_client_id} from an OIDC body would name the wrong thing entirely.
     */
    @Test
    void anOidcConnectionCarriesNoDescriptorUrlAndNoApplicationId() {

        // when
        var resolved = source().resolvedInto(SamlMetadataRequest.builder().provider(IdpProvider.ENTRA)
                .protocol(SsoProtocol.OIDC).aadTenantId(DIRECTORY)
                .config(new SsoProviderConfig(
                        new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null, ENTRA_URL,
                        APPLICATION))
                .build());

        // then
        assertThat(resolved.metadataUrl()).isNull();
        assertThat(resolved.config().samlMetadataUrl()).isNull();
        assertThat(resolved.config().samlApplicationId()).isNull();
        assertThat(resolved.config().oidc().issuer()).isEqualTo("https://acme.okta.com");
    }
}
