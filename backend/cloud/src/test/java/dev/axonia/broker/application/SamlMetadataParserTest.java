package dev.axonia.broker.application;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.adapter.out.http.SamlMetadataSource;
import dev.axonia.broker.domain.BadSsoMetadataException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SamlMetadataParserTest {

    /**
     * Package-private so {@link KeycloakSamlBrokerIntegrationTest} provisions a real Keycloak from the same fixture.
     */
    static final String XML = """
            <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
              <IDPSSODescriptor>
                <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                  <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                    Location="https://idp.acme/saml/sso"/>
              </IDPSSODescriptor>
            </EntityDescriptor>""";

    private static final String TWO_BINDINGS_THREE_CERTS = """
            <EntityDescriptor xmlns="urn:oasis:names:tc:SAML:2.0:metadata"
                              entityID="https://sts.windows.net/tenant/">
              <IDPSSODescriptor protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
                <KeyDescriptor use="encryption">
                  <KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#"><X509Data>
                    <X509Certificate>ENCRYPTIONCERT</X509Certificate>
                  </X509Data></KeyInfo>
                </KeyDescriptor>
                <KeyDescriptor use="signing">
                  <KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#"><X509Data>
                    <X509Certificate>FIRSTCERT</X509Certificate>
                  </X509Data></KeyInfo>
                </KeyDescriptor>
                <KeyDescriptor use="signing">
                  <KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#"><X509Data>
                    <X509Certificate>SECONDCERT</X509Certificate>
                  </X509Data></KeyInfo>
                </KeyDescriptor>
                <SingleSignOnService
                    Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect"
                    Location="https://idp.example/redirect"/>
                <SingleSignOnService
                    Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                    Location="https://idp.example/post"/>
              </IDPSSODescriptor>
            </EntityDescriptor>
            """;

    private static final String ROLE_DESCRIPTOR_CERT_AND_A_REPEATED_IDP_CERT = """
            <EntityDescriptor xmlns="urn:oasis:names:tc:SAML:2.0:metadata"
                              entityID="https://sts.windows.net/tenant/">
              <RoleDescriptor xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                              xsi:type="fed:ApplicationServiceType">
                <KeyDescriptor use="signing">
                  <KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#"><X509Data>
                    <X509Certificate>APPSERVICECERT</X509Certificate>
                  </X509Data></KeyInfo>
                </KeyDescriptor>
              </RoleDescriptor>
              <IDPSSODescriptor protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
                <KeyDescriptor use="signing">
                  <KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#"><X509Data>
                    <X509Certificate>IDPCERT</X509Certificate>
                  </X509Data></KeyInfo>
                </KeyDescriptor>
                <KeyDescriptor use="signing">
                  <KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#"><X509Data>
                    <X509Certificate>IDPCERT</X509Certificate>
                  </X509Data></KeyInfo>
                </KeyDescriptor>
                <SingleSignOnService
                    Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                    Location="https://idp.example/post"/>
              </IDPSSODescriptor>
            </EntityDescriptor>
            """;

    private final SamlMetadataParser parser = new SamlMetadataParser();

    @Test
    void extractsEntityIdSsoUrlAndCert() {

        // when
        var md = parser.parse(XML);

        // then
        assertThat(md.entityId()).isEqualTo("https://idp.acme/sso");
        assertThat(md.ssoUrl()).isEqualTo("https://idp.acme/saml/sso");
        assertThat(md.signingCertificates()).containsExactly("MIIBcert");
    }

    @Test
    void returnsEverySigningCertificateAndNoEncryptionOne() {

        var parsed = new SamlMetadataParser().parse(TWO_BINDINGS_THREE_CERTS);

        assertThat(parsed.signingCertificates()).containsExactly("FIRSTCERT", "SECONDCERT");
    }

    @Test
    void prefersThePostBindingBecauseTheBrokerPostsItsAuthnRequest() {

        var parsed = new SamlMetadataParser().parse(TWO_BINDINGS_THREE_CERTS);

        assertThat(parsed.ssoUrl()).isEqualTo("https://idp.example/post");
    }

    @Test
    void fallsBackToTheRedirectBindingWhenThatIsAllThereIs() {

        var redirectOnly = TWO_BINDINGS_THREE_CERTS.replace("""
                    <SingleSignOnService
                        Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                        Location="https://idp.example/post"/>
                """, "");

        var parsed = new SamlMetadataParser().parse(redirectOnly);

        assertThat(parsed.ssoUrl()).isEqualTo("https://idp.example/redirect");
    }

    @Test
    void refusesADocumentOfferingNeitherBinding() {

        var noUsableBinding = TWO_BINDINGS_THREE_CERTS
                .replace("urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect", "urn:example:carrier-pigeon")
                .replace("urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST", "urn:example:smoke-signal");

        assertThatThrownBy(() -> new SamlMetadataParser().parse(noUsableBinding))
                .isInstanceOf(BadSsoMetadataException.class);
    }

    @Test
    void confinesCertificatesToTheIdpDescriptorAndDeduplicatesARepeatedOne() {

        // A real Entra federation document republishes its signing keys under a RoleDescriptor outside
        // IDPSSODescriptor (fed:ApplicationServiceType among them); that key must not be handed to Keycloak as one
        // that validates this IdP's assertions. IDPCERT is declared twice inside IDPSSODescriptor itself, which one
        // role descriptor may legitimately do, and must still come back once.
        var parsed = new SamlMetadataParser().parse(ROLE_DESCRIPTOR_CERT_AND_A_REPEATED_IDP_CERT);

        assertThat(parsed.signingCertificates()).containsExactly("IDPCERT");
    }

    @Test
    void acceptsAKeyDescriptorWithNoUseAttribute() {

        // given - no `use` attribute at all, which the parser treats as unstated rather than as encryption
        String xml = """
                <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <KeyDescriptor><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                      <X509Data><X509Certificate>UNSTATEDUSECERT</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                    <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                        Location="https://idp.acme/saml/sso"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""";

        // when
        var parsed = parser.parse(xml);

        // then
        assertThat(parsed.signingCertificates()).containsExactly("UNSTATEDUSECERT");
    }

    @Test
    void throwsBadSsoMetadataExceptionOnMissingRequiredElement() {

        // then
        assertThatThrownBy(() -> parser.parse("<not-metadata/>")).isInstanceOf(BadSsoMetadataException.class);
    }

    @Test
    void throwsBadSsoMetadataExceptionOnMalformedXml() {

        // then
        assertThatThrownBy(() -> parser.parse("<unclosed")).isInstanceOf(BadSsoMetadataException.class);
    }

    @Test
    void throwsOnMissingSingleSignOnService() {

        // given
        // Valid entityID + certificate but no SingleSignOnService element — covers the
        // extractSsoUrl path independently of the missing-entityID path.
        String xml = """
                <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                      <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                  </IDPSSODescriptor>
                </EntityDescriptor>""";

        // then
        assertThatThrownBy(() -> parser.parse(xml)).isInstanceOf(BadSsoMetadataException.class)
                .hasMessageContaining("SingleSignOnService");
    }

    @Test
    void throwsOnMissingSsoUrlLocationAttribute() {

        // given
        // SingleSignOnService declares a usable binding but the Location attribute is absent
        // (blank), so no binding on the document resolves to a usable endpoint.
        String xml = """
                <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                      <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                    <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""";

        // then
        assertThatThrownBy(() -> parser.parse(xml)).isInstanceOf(BadSsoMetadataException.class)
                .hasMessageContaining("HTTP-POST or HTTP-Redirect binding");
    }

    @Test
    void throwsOnMissingX509Certificate() {

        // given
        // Valid SSO URL but no certificate element — covers the missing-cert path.
        String xml = """
                <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                        Location="https://idp.acme/saml/sso"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""";

        // then
        assertThatThrownBy(() -> parser.parse(xml)).isInstanceOf(BadSsoMetadataException.class)
                .hasMessageContaining("X509Certificate");
    }

    @Test
    void throwsOnEmptyX509Certificate() {

        // given
        // Certificate element present but content is blank.
        String xml = """
                <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                      <X509Data><X509Certificate>   </X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                    <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                        Location="https://idp.acme/saml/sso"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""";

        // then
        assertThatThrownBy(() -> parser.parse(xml)).isInstanceOf(BadSsoMetadataException.class)
                .hasMessageContaining("X509Certificate");
    }

    /**
     * The document Microsoft actually serves, which this parser refused for as long as the descriptor-URL path has
     * existed.
     *
     * <p>
     * Every Entra federation metadata document opens with a UTF-8 byte-order mark. {@link SamlMetadataSource#bounded}
     * decodes the body with {@code new String(bytes, UTF_8)}, which turns those three bytes into a {@code U+FEFF}
     * character, and a {@code StringReader} carries no encoding for the mark to be a signature of - so the parser met
     * content before the prolog and threw. Everything downstream collapses a refused document to "nothing usable
     * answered", so the failure surfaced as {@code metadata_reachable = false} on a URL that was answering perfectly,
     * on the one vendor this feature exists for, and no test could see it because every fixture in this file was
     * written as a Java text block.
     *
     * <p>
     * The mark is deliberately the only thing tolerated. Leading whitespace before a declaration is malformed XML and a
     * document that carries it is still refused: a BOM is an encoding signature the spec puts before the prolog, and
     * stripping one is finishing the decode rather than forgiving a broken document.
     */
    @Test
    void readsADocumentServedWithAUtf8ByteOrderMark() {

        // given
        String withBom = '\uFEFF' + XML;

        // then
        assertThat(parser.parse(withBom).entityId()).isEqualTo("https://idp.acme/sso");
    }

    @Test
    void stillRefusesLeadingWhitespaceBeforeTheDeclaration() {

        // then
        assertThatThrownBy(() -> parser.parse("\n<?xml version=\"1.0\"?>" + XML))
                .isInstanceOf(BadSsoMetadataException.class);
    }

    @Test
    void rejectsDoctypeDeclarationToPreventXxe() {

        // given
        String xxePayload = """
                <!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <EntityDescriptor entityID="x" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                        Location="https://evil.example/sso"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""";

        // then
        assertThatThrownBy(() -> parser.parse(xxePayload)).isInstanceOf(BadSsoMetadataException.class);
    }
}
