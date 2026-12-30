package dev.axonia.broker.application;

import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.adapter.out.http.HttpOpenIdDiscovery;
import dev.axonia.broker.application.port.out.OpenIdDiscovery.OpenIdProvider;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SsoProviderConfigMapperTest {

    private static final String SAML_XML = """
            <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
              <IDPSSODescriptor>
                <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                  <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                    Location="https://idp.acme/saml/sso"/>
              </IDPSSODescriptor>
            </EntityDescriptor>""";

    /** What a customer's document looks like mid-roll: the certificate going out and the one coming in, both valid. */
    private static final String TWO_CERTIFICATES = """
            <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
              <IDPSSODescriptor>
                <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                  <X509Data><X509Certificate>MIIBoutgoing</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                  <X509Data><X509Certificate>MIIBincoming</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                    Location="https://idp.acme/saml/sso"/>
              </IDPSSODescriptor>
            </EntityDescriptor>""";

    private final SsoProviderConfigMapper mapper = new SsoProviderConfigMapper();

    /**
     * A descriptor-URL connection as it reaches the mapper, which is the only shape in which a URL ever gets here.
     * {@code SamlMetadataUrlSource} dereferenced {@code url}, it answered, and {@code SAML_XML} stands for the document
     * <em>it served</em> - not for a paste. A URL that answered nothing arrives with the URL stripped off the config
     * entirely, which is why no fixture here pairs one with a pasted document.
     */
    private static SsoProviderConfig samlConfigResolvedFromAnAnsweringUrl(String url) {

        return new SsoProviderConfig(null, SAML_XML, url, null);
    }

    /**
     * The mapping of a connection whose provider did not answer, which is every case below that is about a field the
     * administrator typed rather than one the provider published.
     */
    private Map<String, String> undiscovered(SsoProtocol protocol, SsoProviderConfig config) {

        return mapper.toBrokerConfig(protocol, config, null);
    }

    @Test
    void toBrokerConfig_saml_emitsAllTheKeysKeycloakOtherwiseDefaultsWrong() {

        // given
        var config = new SsoProviderConfig(null, SAML_XML);

        // when
        var actual = undiscovered(SsoProtocol.SAML, config);

        // then
        assertThat(actual).containsEntry("idpEntityId", "https://idp.acme/sso")
                .containsEntry("singleSignOnServiceUrl", "https://idp.acme/saml/sso")
                .containsEntry("signingCertificate", "MIIBcert").containsEntry("postBindingResponse", "true")
                .containsEntry("postBindingAuthnRequest", "true").containsEntry("validateSignature", "true")
                .containsEntry("wantAssertionsSigned", "true").containsEntry("principalType", "SUBJECT")
                .containsEntry("nameIDPolicyFormat", "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress")
                .doesNotContainKey("entityId");
    }

    /**
     * The write that makes a customer's certificate roll over on its own. Keycloak downloads and caches the validating
     * certificates from this URL and refreshes them on its own schedule, so nothing here ever rewrites a certificate.
     */
    @Test
    void handsKeycloakTheDescriptorUrlAndTurnsItsOwnFetchOn() {

        // given - the config a descriptor-URL connection reaches the mapper with: the URL, and the document fetched
        // from it, which is where idpEntityId and singleSignOnServiceUrl still have to come from
        var config = samlConfigResolvedFromAnAnsweringUrl("https://idp.acme/metadata");

        // when
        var actual = undiscovered(SsoProtocol.SAML, config);

        // then
        assertThat(actual).containsEntry("metadataDescriptorUrl", "https://idp.acme/metadata")
                .containsEntry("useMetadataDescriptorUrl", "true").containsEntry("idpEntityId", "https://idp.acme/sso")
                .containsEntry("singleSignOnServiceUrl", "https://idp.acme/saml/sso");
    }

    /**
     * The one that matters. Sending both a descriptor URL and a static certificate would leave a certificate on the row
     * that Keycloak ignores, so the next person to read the config would be misled about which one is load bearing.
     */
    @Test
    void omitsTheStaticCertificateWhenKeycloakFetchesItsOwn() {

        // when
        var actual = undiscovered(SsoProtocol.SAML, samlConfigResolvedFromAnAnsweringUrl("https://idp.acme/metadata"));

        // then
        assertThat(actual).doesNotContainKey("signingCertificate");
    }

    /**
     * Also the shape a connection falls back to when its descriptor URL answered nothing: the URL is stripped from the
     * config precisely so that the certificates it already holds keep being handed over.
     */
    @Test
    void stillWritesTheCertificatesOnThePastePath() {

        // when
        var actual = undiscovered(SsoProtocol.SAML, new SsoProviderConfig(null, SAML_XML));

        // then
        assertThat(actual).containsEntry("signingCertificate", "MIIBcert").doesNotContainKey("useMetadataDescriptorUrl")
                .doesNotContainKey("metadataDescriptorUrl");
    }

    /**
     * The trust root is a fact about what Keycloak was handed, so it is computed from the same input
     * {@code validatingKeysOf} reads and by the same class. Two spellings of "does the resolved config carry a URL"
     * would drift, and this one decides whether a SAML sign-in may prove a Microsoft directory.
     */
    @Test
    void trustRootIsTheDescriptorUrlExactlyWhenKeycloakIsHandedOne() {

        var descriptor = samlConfigResolvedFromAnAnsweringUrl("https://idp.acme/metadata");
        var pasted = new SsoProviderConfig(null, SAML_XML);

        assertThat(SsoProviderConfigMapper.trustRootOf(SsoProtocol.SAML, descriptor))
                .isEqualTo(SamlTrustRoot.DESCRIPTOR_URL);
        assertThat(SsoProviderConfigMapper.trustRootOf(SsoProtocol.SAML, pasted))
                .isEqualTo(SamlTrustRoot.PASTED_CERTIFICATE);
        assertThat(undiscovered(SsoProtocol.SAML, descriptor)).containsEntry("useMetadataDescriptorUrl", "true");
        assertThat(undiscovered(SsoProtocol.SAML, pasted)).doesNotContainKey("useMetadataDescriptorUrl");
    }

    @Test
    void anOidcConnectionRestsOnNoSamlTrustRoot() {

        assertThat(
                SsoProviderConfigMapper.trustRootOf(SsoProtocol.OIDC,
                        new SsoProviderConfig(new SsoProviderConfig.OidcConfig(
                                "https://login.microsoftonline.com/t/v2.0", "client", "secret", "openid"), null)))
                .isNull();
    }

    /**
     * The slice's headline parser fix, asserted where it is actually spent. Every other assertion on
     * {@code signingCertificate} uses a one-certificate document, so the {@code String.join(",", ...)} could be mutated
     * to {@code getFirst()} and the whole suite would stay green - while a customer mid-certificate-roll got one of
     * their two valid certificates handed to Keycloak and half their sign-ins started failing.
     *
     * <p>
     * Keycloak's own field help documents the comma-separated form: "Multiple certificates can be entered separated by
     * commas (,)". Order follows document order, because that is the order the parser reads them in.
     */
    @Test
    void handsKeycloakEveryCertificateAMidRollDocumentPublishes() {

        // when
        var actual = undiscovered(SsoProtocol.SAML, new SsoProviderConfig(null, TWO_CERTIFICATES));

        // then
        assertThat(actual).containsEntry("signingCertificate", "MIIBoutgoing,MIIBincoming");
    }

    /**
     * A SAML connection now says where its metadata is in either of two ways, so the shape check no longer demands the
     * paste. What stops a URL-only config here is that nothing has read the document yet, which is a different problem
     * and says so - the message is asserted rather than the exception type for exactly that reason.
     */
    @Test
    void aConfigNamingOnlyADescriptorUrlIsNotRefusedForHavingNoPaste() {

        // given - the state a URL-only body is in before SamlMetadataUrlSource has fetched anything
        var config = new SsoProviderConfig(null, null, "https://idp.acme/metadata", null);

        // when/then
        assertThatThrownBy(() -> undiscovered(SsoProtocol.SAML, config)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("has not been read yet").hasMessageNotContaining("requires either");
    }

    /**
     * The other half of the same case, one step later: a descriptor URL that answered nothing leaves a connection with
     * nothing to broker from, and a draft carrying its URL is what a write becomes rather than a failure.
     */
    @Test
    void aResolvedDescriptorUrlThatAnsweredNothingIsADraft() {

        var config = new SsoProviderConfig(null, null, "https://idp.acme/metadata", null);

        assertThat(SsoProviderConfigMapper.isSamlDraft(SsoProtocol.SAML, config)).isTrue();
    }

    @Test
    void aSamlConfigCarryingNeitherIsADraft() {

        assertThat(SsoProviderConfigMapper.isSamlDraft(SsoProtocol.SAML, new SsoProviderConfig(null, "  "))).isTrue();
    }

    @Test
    void toBrokerConfig_oidc_mapsIssuerClientIdAndSecret() {

        // given
        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null);

        // when
        var actual = undiscovered(SsoProtocol.OIDC, config);

        // then
        assertThat(actual).containsEntry("issuer", "https://acme.okta.com").containsEntry("clientId", "cid")
                .containsEntry("clientSecret", "sec").doesNotContainKey("defaultScope");
    }

    /**
     * The regression this whole set exists for. Keycloak discovers nothing for itself, so an identity provider
     * provisioned without an authorization endpoint reaches {@code UriBuilder.fromUri(null)} on the first sign-in and
     * dies with {@code couldNotSendAuthenticationRequestMessage} before the customer's provider is contacted. Every
     * OIDC connection axonia created went in that way; the broker-login tests never saw it because they all drive a
     * hand-written identity provider from the realm import file.
     */
    @Test
    void toBrokerConfig_oidcWithADiscoveredProvider_handsKeycloakTheEndpointsItCannotFindItself() {

        // given
        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", "openid email profile"), null);
        var discovered = new OpenIdProvider("https://acme.okta.com", "https://acme.okta.com/authorize",
                "https://acme.okta.com/token", "https://acme.okta.com/keys");

        // when
        var actual = mapper.toBrokerConfig(SsoProtocol.OIDC, config, discovered);

        // then
        assertThat(actual).containsEntry("authorizationUrl", "https://acme.okta.com/authorize")
                .containsEntry("tokenUrl", "https://acme.okta.com/token")
                .containsEntry("jwksUrl", "https://acme.okta.com/keys");
    }

    /**
     * Keycloak defaults an OIDC identity provider's signature validation to <em>off</em>, exactly as it defaults the
     * SAML one, so a broker that never asserts this accepts an ID token whose signature it did not check.
     */
    @Test
    void toBrokerConfig_oidcWithADiscoveredProvider_validatesTheTokenSignature() {

        // given
        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null);
        var discovered = new OpenIdProvider("https://acme.okta.com", "https://acme.okta.com/authorize",
                "https://acme.okta.com/token", "https://acme.okta.com/keys");

        // when
        var actual = mapper.toBrokerConfig(SsoProtocol.OIDC, config, discovered);

        // then
        assertThat(actual).containsEntry("useJwksUrl", "true").containsEntry("validateSignature", "true");
    }

    /**
     * Claiming validation against keys Keycloak has no way to fetch would be a worse lie than not claiming it: the
     * broker would refuse every token instead of accepting an unchecked one, and the fault would read as the
     * customer's.
     */
    @Test
    void toBrokerConfig_oidcWithNoJwksUri_claimsNoSignatureValidation() {

        // given
        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null);
        var discovered = new OpenIdProvider("https://acme.okta.com", "https://acme.okta.com/authorize",
                "https://acme.okta.com/token", null);

        // when
        var actual = mapper.toBrokerConfig(SsoProtocol.OIDC, config, discovered);

        // then
        assertThat(actual).doesNotContainKey("jwksUrl").doesNotContainKey("useJwksUrl")
                .doesNotContainKey("validateSignature");
    }

    /**
     * The authorization endpoint is the one of the three the browser is sent to rather than one Keycloak dereferences,
     * so this is a downgrade and a redirection rather than request forgery - and it is refused by the same rule,
     * because a broker that sends a customer's people to a plaintext address has already lost the sign-in whatever
     * happens next.
     */
    @Test
    void toBrokerConfig_oidcDocumentNamingAPlaintextAuthorizationEndpoint_throwsValidationException() {

        // given
        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null);
        var discovered = new OpenIdProvider("https://acme.okta.com", "http://acme.okta.com/authorize",
                "https://acme.okta.com/token", "https://acme.okta.com/keys");

        // when/then
        assertThatThrownBy(() -> mapper.toBrokerConfig(SsoProtocol.OIDC, config, discovered))
                .isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_DISCOVERY_ENDPOINT_INVALID")
                .hasMessageContaining("authorization endpoint");
    }

    /**
     * The key set is fetched by Keycloak, from inside the private network, and is claimed alongside
     * {@code validateSignature=true} - so an unchecked one would have the broker trusting whatever answered an address
     * of the document author's choosing to say which signatures are good.
     */
    @Test
    void toBrokerConfig_oidcDocumentNamingAPrivateKeySet_throwsValidationException() {

        // given
        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null);
        var discovered = new OpenIdProvider("https://acme.okta.com", "https://acme.okta.com/authorize",
                "https://acme.okta.com/token", "https://169.254.169.254/latest/meta-data/");

        // when/then
        assertThatThrownBy(() -> mapper.toBrokerConfig(SsoProtocol.OIDC, config, discovered))
                .isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_DISCOVERY_ENDPOINT_INVALID").hasMessageContaining("key set");
    }

    /**
     * The endpoints do <strong>not</strong> have to live on the issuer's host, and tightening the rule to say they do
     * would break Google. These are the values Google's own document served on 2026-09-10: three hosts, and not one
     * registrable domain shared between them. Public reachability is the strongest rule this can hold a generic
     * connection to.
     */
    @Test
    void toBrokerConfig_oidcDocumentSpreadingItsEndpointsAcrossHosts_isAccepted() {

        // given
        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://accounts.google.com", "cid", "sec", null), null);
        var discovered = new OpenIdProvider("https://accounts.google.com",
                "https://accounts.google.com/o/oauth2/v2/auth", "https://oauth2.googleapis.com/token",
                "https://www.googleapis.com/oauth2/v3/certs");

        // when
        var actual = mapper.toBrokerConfig(SsoProtocol.OIDC, config, discovered);

        // then
        assertThat(actual).containsEntry("tokenUrl", "https://oauth2.googleapis.com/token").containsEntry("jwksUrl",
                "https://www.googleapis.com/oauth2/v3/certs");
    }

    /**
     * A provider that did not answer costs the connection its endpoints, not its existence: the issuer check stamped by
     * the same write is what reports the absence, and a re-save once the provider is up fills them in.
     */
    @Test
    void toBrokerConfig_oidcWithNoDiscovery_writesNoEndpointsRatherThanBlankOnes() {

        // given
        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", null), null);

        // when
        var actual = undiscovered(SsoProtocol.OIDC, config);

        // then
        assertThat(actual).doesNotContainKey("authorizationUrl").doesNotContainKey("tokenUrl");
    }

    @Test
    void toBrokerConfig_oidcWithScopes_includesDefaultScope() {

        // given
        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "sec", "openid profile"), null);

        // when
        var actual = undiscovered(SsoProtocol.OIDC, config);

        // then
        assertThat(actual).containsEntry("defaultScope", "openid profile");
    }

    @Test
    void toBrokerConfig_oidcProtocolWithSamlOnlyConfig_throwsValidationException() {

        // given - protocol OIDC but config only has samlMetadataXml, no oidc block
        var config = new SsoProviderConfig(null, SAML_XML);

        // when/then
        assertThatThrownBy(() -> undiscovered(SsoProtocol.OIDC, config)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("OIDC");
    }

    @Test
    void toBrokerConfig_samlProtocolWithOidcOnlyConfig_throwsValidationException() {

        // given - protocol SAML but config only has an oidc block, no samlMetadataXml
        var config = new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://issuer", "cid", "sec", null),
                null);

        // when/then
        assertThatThrownBy(() -> undiscovered(SsoProtocol.SAML, config)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("SAML");
    }

    @Test
    void toBrokerConfig_samlProtocolWithBothOidcAndSamlConfig_throwsValidationException() {

        // given
        var config = new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://issuer", "cid", "sec", null),
                SAML_XML);

        // when/then
        assertThatThrownBy(() -> undiscovered(SsoProtocol.SAML, config)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("SAML");
    }

    /** {@code URI.create} throws for a value that is not even syntactically a URI, not only for a wrong scheme. */
    @Test
    void anIssuerThatIsNotAValidUriIsRefused() {

        assertThatThrownBy(
                () -> undiscovered(SsoProtocol.OIDC,
                        new SsoProviderConfig(
                                new SsoProviderConfig.OidcConfig("https://exa mple.com", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("https");
    }

    /** An issuer is a login target: it must be https, on a host, and not a private address. */
    @Test
    void anIssuerThatIsNotAnHttpsUrlIsRefused() {

        assertThatThrownBy(
                () -> undiscovered(SsoProtocol.OIDC,
                        new SsoProviderConfig(
                                new SsoProviderConfig.OidcConfig("http://idp.example", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("https");
    }

    @Test
    void anIssuerOnALoopbackOrPrivateHostIsRefused() {

        assertThatThrownBy(() -> undiscovered(SsoProtocol.OIDC,
                new SsoProviderConfig(
                        new SsoProviderConfig.OidcConfig("https://127.0.0.1/realms/x", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> undiscovered(SsoProtocol.OIDC,
                new SsoProviderConfig(
                        new SsoProviderConfig.OidcConfig("https://10.0.0.5/realms/x", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void aPublicHttpsIssuerIsAccepted() {

        assertThat(undiscovered(SsoProtocol.OIDC, new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "secret", null), null)))
                .containsEntry("issuer", "https://acme.okta.com");
    }

    /** {@code https:///realms/x} is a distinct refusal from a wrong scheme: it is syntactically https with no host. */
    @Test
    void anIssuerWithNoHostIsRefused() {

        assertThatThrownBy(
                () -> undiscovered(SsoProtocol.OIDC,
                        new SsoProviderConfig(
                                new SsoProviderConfig.OidcConfig("https:///realms/x", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("https");
    }

    /**
     * {@code fc00::/7} (RFC 4193 unique local) is the range actually used for private IPv6 addressing today;
     * {@link java.net.InetAddress#isSiteLocalAddress()} only recognizes the deprecated {@code fec0::/10}.
     */
    @Test
    void anIssuerOnAUniqueLocalIpv6HostIsRefused() {

        assertThatThrownBy(
                () -> undiscovered(SsoProtocol.OIDC,
                        new SsoProviderConfig(
                                new SsoProviderConfig.OidcConfig("https://[fd00::1]/", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class);
        // fc00::/7 spans both leading octets Java gives no predicate for; fd00 above and fc00 here.
        assertThatThrownBy(
                () -> undiscovered(SsoProtocol.OIDC,
                        new SsoProviderConfig(
                                new SsoProviderConfig.OidcConfig("https://[fc00::1]/", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class);
    }

    /** A public IPv6 literal must not be caught by the new unique-local predicate. */
    @Test
    void aPublicIpv6HttpsIssuerIsAccepted() {

        assertThat(undiscovered(SsoProtocol.OIDC, new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://[2001:4860:4860::8888]/", "cid", "secret", null), null)))
                .containsEntry("issuer", "https://[2001:4860:4860::8888]/");
    }

    @Test
    void anIssuerOnALinkLocalHostIsRefused() {

        assertThatThrownBy(
                () -> undiscovered(SsoProtocol.OIDC,
                        new SsoProviderConfig(
                                new SsoProviderConfig.OidcConfig("https://169.254.1.1/", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void anIssuerOnAnAnyLocalOrMulticastHostIsRefused() {

        assertThatThrownBy(
                () -> undiscovered(SsoProtocol.OIDC,
                        new SsoProviderConfig(
                                new SsoProviderConfig.OidcConfig("https://0.0.0.0/", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(
                () -> undiscovered(SsoProtocol.OIDC,
                        new SsoProviderConfig(
                                new SsoProviderConfig.OidcConfig("https://224.0.0.1/", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class);
    }

    /**
     * No legitimate issuer carries embedded credentials; the string is confusable even though the host check is not.
     */
    @Test
    void anIssuerCarryingUserinfoIsRefused() {

        assertThatThrownBy(() -> undiscovered(SsoProtocol.OIDC,
                new SsoProviderConfig(
                        new SsoProviderConfig.OidcConfig("https://evil.com@internal/", "cid", "secret", null), null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("userinfo");
    }

    /** RFC 3986 makes the scheme comparison case-insensitive. */
    @Test
    void anUppercaseHttpsSchemeIsAccepted() {

        assertThat(undiscovered(SsoProtocol.OIDC, new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("HTTPS://acme.okta.com", "cid", "secret", null), null)))
                .containsEntry("issuer", "HTTPS://acme.okta.com");
    }

    /**
     * With the {@code @NotBlank} gone, an absent issuer reaching the shape check must refuse rather than throw - and
     * say that it is missing rather than that it is malformed. Those are different problems and point a caller at
     * different fields, so the message is asserted rather than only the exception type.
     */
    @Test
    void toBrokerConfig_oidcWithANullIssuer_isRefusedForBeingMissingRatherThanMalformed() {

        var config = new SsoProviderConfig(new SsoProviderConfig.OidcConfig(null, "cid", "secret", null), null);

        assertThatThrownBy(() -> undiscovered(SsoProtocol.OIDC, config)).isInstanceOf(ValidationException.class)
                .hasFieldOrPropertyWithValue("code", "SSO_ISSUER_INVALID").hasMessageContaining("missing")
                .hasMessageNotContaining("https");
    }

    @Test
    void toBrokerConfig_oidcWithABlankIssuer_isRefusedTheSameWay() {

        var config = new SsoProviderConfig(new SsoProviderConfig.OidcConfig("  ", "cid", "secret", null), null);

        assertThatThrownBy(() -> undiscovered(SsoProtocol.OIDC, config)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("missing");
    }

    /**
     * A host that does not resolve is <strong>accepted</strong>, and that is the decision worth pinning rather than an
     * incidental one. Non-resolution is not evidence of anything: failing a connection write on a DNS blip, or on a
     * host whose record has not propagated yet, would be the wrong direction to be wrong in while nothing on this path
     * dereferences the URL. The load-bearing control is {@link HttpOpenIdDiscovery}, which re-resolves the host and
     * refuses every non-public address before a byte leaves.
     *
     * <p>
     * {@code .invalid} is reserved by RFC 2606 precisely so that it never resolves, which is what makes this
     * deterministic rather than dependent on whichever names happen not to exist today.
     */
    @Test
    void anIssuerOnAHostThatDoesNotResolveIsAccepted() {

        assertThat(
                undiscovered(SsoProtocol.OIDC,
                        new SsoProviderConfig(new SsoProviderConfig.OidcConfig("https://idp.no-such-host.invalid/",
                                "cid", "secret", null), null)))
                .containsEntry("issuer", "https://idp.no-such-host.invalid/");
    }
}
