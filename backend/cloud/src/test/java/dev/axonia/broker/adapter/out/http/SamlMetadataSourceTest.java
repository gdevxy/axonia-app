package dev.axonia.broker.adapter.out.http;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.SamlMetadataParser.SamlIdpMetadata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SamlMetadataSourceTest {

    private static final String URL = "https://idp.example/metadata";
    private static final int MAX_BODY_BYTES = OutboundFetchGuard.DEFAULT_MAX_BODY_BYTES;

    private static final String TWO_BINDINGS_THREE_CERTS = """
            <EntityDescriptor xmlns="urn:oasis:names:tc:SAML:2.0:metadata"
                              entityID="https://sts.windows.net/tenant/">
              <IDPSSODescriptor protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">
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
                <KeyDescriptor use="signing">
                  <KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#"><X509Data>
                    <X509Certificate>THIRDCERT</X509Certificate>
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

    private MockRestServiceServer server;
    private SamlMetadataSource source;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        source = new SamlMetadataSource(builder.build(), false);
    }

    @Test
    void refusesAUrlThatIsNotHttps() {

        assertThat(source.fetch("http://idp.example/metadata")).isEmpty();
    }

    @Test
    void refusesAUrlCarryingUserinfo() {

        assertThat(source.fetch("https://user:pass@idp.example/metadata")).isEmpty();
    }

    @Test
    void refusesAUrlThatIsNotAUrlAtAll() {

        assertThat(source.fetch("ht tp://broken")).isEmpty();

        server.verify();
    }

    @Test
    void refusesAUrlWithNoHost() {

        assertThat(source.fetch("https:///metadata")).isEmpty();

        server.verify();
    }

    /**
     * {@code saml_metadata_url} is a nullable column, so the write path and the sweep will both hold connections whose
     * URL is null; a port documented to collapse every non-answer to empty must not throw on one.
     */
    @Test
    void answersEmptyForANullUrl() {

        assertThat(source.fetch(null)).isEmpty();

        server.verify();
    }

    @Test
    void answersEmptyForABlankUrl() {

        assertThat(source.fetch("   ")).isEmpty();

        server.verify();
    }

    /**
     * The body is <strong>valid metadata</strong>, so this fails for the status alone. Answering a 404 with an empty
     * body, as this once did, left the parse failing too: the {@code is2xxSuccessful} check could be deleted outright
     * and the test would still pass, which made it a test of nothing.
     */
    @Test
    void answersEmptyForANonSuccessResponse() {
        server.expect(requestTo(URL)).andRespond(
                withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_XML).body(TWO_BINDINGS_THREE_CERTS));

        assertThat(source.fetch(URL)).isEmpty();
    }

    /**
     * Oversized but otherwise <strong>valid</strong> metadata, for the same reason: a body of {@code "x"} repeated is
     * not XML, so deleting the ceiling would leave the parse to refuse it and this test would go on passing while the
     * control it names was gone.
     */
    @Test
    void answersEmptyForABodyOverTheCeiling() {
        server.expect(requestTo(URL)).andRespond(withSuccess(oversizedButValid(), MediaType.APPLICATION_XML));

        assertThat(source.fetch(URL)).isEmpty();
    }

    @Test
    void fetchUsableDocument_answersEmptyForANonSuccessResponse() {
        server.expect(requestTo(URL)).andRespond(
                withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_XML).body(TWO_BINDINGS_THREE_CERTS));

        assertThat(source.fetchUsableDocument(URL)).isEmpty();
    }

    @Test
    void fetchUsableDocument_answersEmptyForABodyOverTheCeiling() {
        server.expect(requestTo(URL)).andRespond(withSuccess(oversizedButValid(), MediaType.APPLICATION_XML));

        assertThat(source.fetchUsableDocument(URL)).isEmpty();
    }

    /**
     * The same document the parser accepts, padded past the ceiling with an XML comment so that size is the only thing
     * wrong with it.
     */
    private static String oversizedButValid() {

        return TWO_BINDINGS_THREE_CERTS.replace("</EntityDescriptor>",
                "<!--" + "x".repeat(MAX_BODY_BYTES) + "-->\n</EntityDescriptor>");
    }

    @Test
    void answersEmptyRatherThanThrowingWhenTheDocumentIsNotMetadata() {
        server.expect(requestTo(URL)).andRespond(withSuccess("<html/>", MediaType.APPLICATION_XML));

        assertThat(source.fetch(URL)).isEmpty();
    }

    /**
     * The filter that keeps a 200 from becoming a failed write. A caller of
     * {@link SamlMetadataSource#fetchUsableDocument} hands the body onward to something that parses it and throws on
     * what it cannot read, so a proxy interstitial, a captive-portal login or an HTML error page served with a 200 has
     * to be refused here or it fails a configuration write that must never fail.
     */
    @Test
    void fetchUsableDocument_answersEmptyForATwoHundredThatIsNotMetadata() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess("<html><body>Sign in to the proxy</body></html>", MediaType.TEXT_HTML));

        assertThat(source.fetchUsableDocument(URL)).isEmpty();
    }

    @Test
    void fetchUsableDocument_answersWithTheDocumentItselfWhenItIsMetadata() {
        server.expect(requestTo(URL)).andRespond(withSuccess(TWO_BINDINGS_THREE_CERTS, MediaType.APPLICATION_XML));

        assertThat(source.fetchUsableDocument(URL)).get().asString().contains("FIRSTCERT");
    }

    /** The whole reason this port never throws: an unreachable identity provider is not an answer either way. */
    @Test
    void answersEmptyRatherThanThrowingWhenTheTransportFails() {
        server.expect(requestTo(URL)).andRespond(withException(new IOException("connection reset")));

        assertThat(source.fetch(URL)).isEmpty();
    }

    @Test
    void parsesADocumentThatAnswers() {
        server.expect(requestTo(URL)).andRespond(withSuccess(TWO_BINDINGS_THREE_CERTS, MediaType.APPLICATION_XML));

        assertThat(source.fetch(URL)).get().extracting(SamlIdpMetadata::entityId)
                .isEqualTo("https://sts.windows.net/tenant/");
    }

    /**
     * The SSRF control, exercised with the address check on.
     *
     * <p>
     * The client is bound to a mock server carrying <strong>no expectations at all</strong>, which is what makes this
     * able to fail. A client bound to nothing would let a request that escaped the guard die of connection-refused or
     * an unknown host, {@link SamlMetadataSource} would swallow that as it swallows any transport failure, and the
     * assertion below would still pass - proving only that {@code localhost:443} is closed on this machine. An
     * unexpected request against this server raises an {@link AssertionError} instead, which passes straight through
     * the source's {@code catch (RuntimeException)}.
     */
    @Test
    void refusesADestinationThatResolvesOffThePublicInternet() {
        var guarded = guardedAgainstAnyRequestLeaving();

        assertThat(guarded.fetch("https://localhost/metadata")).isEmpty();

        server.verify();
    }

    private SamlMetadataSource guardedAgainstAnyRequestLeaving() {

        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new SamlMetadataSource(builder.build(), true);
    }
}
