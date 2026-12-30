package dev.axonia.broker.adapter.out.http;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.ConnectionIssuerCheck;
import dev.axonia.broker.application.port.out.OpenIdDiscovery.OpenIdProvider;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpOpenIdDiscoveryTest {

    private static final String ISSUER = "https://login.acme.example/realms/staff";
    private static final String WELL_KNOWN = ISSUER + "/.well-known/openid-configuration";

    private static final String ENTRA_ISSUER = "https://login.microsoftonline.com/a1b2c3d4-0000-4000-8000-0123456789ab/v2.0";
    private static final String ENTRA_WELL_KNOWN = ENTRA_ISSUER + "/.well-known/openid-configuration";
    private static final String CLIENT_ID = "d4c3b2a1-0000-4000-8000-ba9876543210";

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private MockRestServiceServer server;
    private HttpOpenIdDiscovery discovery;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        discovery = new HttpOpenIdDiscovery(builder.build(), MAPPER, false);
    }

    @Test
    void readsTheIssuerTheDiscoveryDocumentDeclares() {
        server.expect(requestTo(WELL_KNOWN))
                .andRespond(withSuccess("{\"issuer\":\"" + ISSUER + "\"}", MediaType.APPLICATION_JSON));

        assertThat(discovery.issuerAt(ISSUER)).contains(ISSUER);
    }

    /**
     * The endpoints are read under the snake-case names the specification gives them, which is the whole reason this
     * adapter widened past the issuer: Keycloak discovers nothing for itself, so whatever is not read here is not
     * provisioned, and an identity provider missing its authorization endpoint cannot send anybody anywhere.
     */
    @Test
    void readsTheEndpointsKeycloakHasToBeHandedRatherThanTheIssuerAlone() {
        server.expect(requestTo(WELL_KNOWN)).andRespond(withSuccess("""
                {"issuer":"%s",
                 "authorization_endpoint":"%s/authorize",
                 "token_endpoint":"%s/token",
                 "jwks_uri":"%s/keys"}""".formatted(ISSUER, ISSUER, ISSUER, ISSUER), MediaType.APPLICATION_JSON));

        assertThat(discovery.providerAt(ISSUER, null))
                .contains(new OpenIdProvider(ISSUER, ISSUER + "/authorize", ISSUER + "/token", ISSUER + "/keys"));
    }

    /** A document naming no endpoints is still an answer about the issuer, so it is not collapsed to empty. */
    @Test
    void leavesAnAbsentEndpointNullRatherThanRefusingTheWholeDocument() {
        server.expect(requestTo(WELL_KNOWN))
                .andRespond(withSuccess("{\"issuer\":\"" + ISSUER + "\"}", MediaType.APPLICATION_JSON));

        assertThat(discovery.providerAt(ISSUER, null)).contains(new OpenIdProvider(ISSUER, null, null, null));
    }

    /**
     * The keys an Entra app registration signs with are published only in the document fetched for that registration
     * when it carries a custom signing key, and the generic document names the directory's keys instead. Handing
     * Keycloak the generic {@code jwks_uri} made it refuse a token that was entirely valid.
     */
    @Test
    void asksMicrosoftForTheDocumentBelongingToTheApplication() {
        server.expect(requestTo(ENTRA_WELL_KNOWN + "?appid=" + CLIENT_ID)).andRespond(withSuccess(
                "{\"jwks_uri\":\"" + ENTRA_ISSUER + "/keys?appid=" + CLIENT_ID + "\"}", MediaType.APPLICATION_JSON));

        assertThat(discovery.providerAt(ENTRA_ISSUER, CLIENT_ID))
                .contains(new OpenIdProvider(null, null, null, ENTRA_ISSUER + "/keys?appid=" + CLIENT_ID));
    }

    /** No client in hand is the issuer check's case, and the issuer is the same in both of Microsoft's documents. */
    @Test
    void asksMicrosoftGenericallyWhenNoApplicationIsInHand() {
        server.expect(requestTo(ENTRA_WELL_KNOWN))
                .andRespond(withSuccess("{\"issuer\":\"" + ENTRA_ISSUER + "\"}", MediaType.APPLICATION_JSON));

        assertThat(discovery.issuerAt(ENTRA_ISSUER)).contains(ENTRA_ISSUER);
    }

    /** Every other provider gets the address the specification gives, parameter and all left off. */
    @Test
    void sendsNoProviderButMicrosoftAParameterItNeverAskedFor() {
        server.expect(requestTo(WELL_KNOWN))
                .andRespond(withSuccess("{\"issuer\":\"" + ISSUER + "\"}", MediaType.APPLICATION_JSON));

        assertThat(discovery.providerAt(ISSUER, CLIENT_ID)).contains(new OpenIdProvider(ISSUER, null, null, null));
    }

    /**
     * The issuer the provider declares is handed back as it stands, differing from the one asked about and all. Whether
     * the two match is {@link ConnectionIssuerCheck}'s judgement, not this adapter's, so a mismatch must not be
     * flattened into an empty answer here - that would make "the provider named somebody else" indistinguishable from
     * "nothing answered".
     */
    @Test
    void handsBackAMismatchedIssuerRatherThanSwallowingIt() {
        server.expect(requestTo(WELL_KNOWN))
                .andRespond(withSuccess("{\"issuer\":\"https://evil.example\"}", MediaType.APPLICATION_JSON));

        assertThat(discovery.issuerAt(ISSUER)).contains("https://evil.example");
    }

    /** A host serving something else at the well-known path is not a provider, and must not read as one. */
    @Test
    void answersEmptyWhenTheWellKnownPathIsNotThere() {
        server.expect(requestTo(WELL_KNOWN)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(discovery.issuerAt(ISSUER)).isEmpty();
    }

    @Test
    void answersEmptyWhenTheProviderIsBroken() {
        server.expect(requestTo(WELL_KNOWN)).andRespond(withServerError());

        assertThat(discovery.issuerAt(ISSUER)).isEmpty();
    }

    /** The whole reason this port never throws: an unreachable provider is not an answer either way. */
    @Test
    void answersEmptyRatherThanThrowingWhenTheTransportFails() {
        server.expect(requestTo(WELL_KNOWN)).andRespond(withException(new IOException("connection reset")));

        assertThat(discovery.issuerAt(ISSUER)).isEmpty();
    }

    @Test
    void answersEmptyWhenTheDocumentCarriesNoIssuer() {
        server.expect(requestTo(WELL_KNOWN)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(discovery.issuerAt(ISSUER)).isEmpty();
    }

    @Test
    void answersEmptyWhenTheBodyIsNotADiscoveryDocumentAtAll() {
        server.expect(requestTo(WELL_KNOWN)).andRespond(withSuccess("<html>hello</html>", MediaType.TEXT_HTML));

        assertThat(discovery.issuerAt(ISSUER)).isEmpty();
    }

    /** An issuer written with a trailing slash must not compose a doubled one, which no provider serves. */
    @Test
    void appendsTheWellKnownPathToAnIssuerEndingInASlash() {
        server.expect(requestTo(WELL_KNOWN))
                .andRespond(withSuccess("{\"issuer\":\"" + ISSUER + "\"}", MediaType.APPLICATION_JSON));

        assertThat(discovery.issuerAt(ISSUER + "/")).contains(ISSUER);
    }

    @Test
    void answersEmptyWithoutLookingUpANullIssuer() {
        assertThat(discovery.issuerAt(null)).isEmpty();

        server.verify();
    }

    @Test
    void answersEmptyWithoutLookingUpABlankIssuer() {
        assertThat(discovery.issuerAt("   ")).isEmpty();

        server.verify();
    }

    @Test
    void refusesAnIssuerThatIsNotAUrlAtAll() {
        assertThat(discovery.issuerAt("ht tp://broken")).isEmpty();

        server.verify();
    }

    /** Matching what {@code SsoProviderConfigMapper} refuses to store in the first place. */
    @Test
    void refusesAPlaintextIssuer() {
        assertThat(discovery.issuerAt("http://login.acme.example")).isEmpty();

        server.verify();
    }

    @Test
    void refusesAnIssuerWithNoHost() {
        assertThat(discovery.issuerAt("https:///realms/staff")).isEmpty();

        server.verify();
    }

    @Test
    void refusesAnIssuerCarryingCredentials() {
        assertThat(discovery.issuerAt("https://user:secret@login.acme.example")).isEmpty();

        server.verify();
    }

    /**
     * A redirect is not an answer, and is read exactly as a 404 is.
     *
     * <p>
     * Be precise about what this proves, because the temptation is to read it as the SSRF control and it is not.
     * {@link org.springframework.test.web.client.MockRestServiceServer} never follows a hop whatever the transport is
     * configured to do, so this test cannot fail on a build that dropped the redirect ban. What it does pin is the
     * adapter's own reading: handed a 3xx, it answers empty rather than treating the body as a discovery document.
     *
     * <p>
     * The control itself - the transport refusing to chase the hop at all - is proved by
     * {@code SsoDiscoveryConfigTest}, against a real loopback server that would be reached if the ban were lifted. A
     * reader deciding whether the ban is still needed has to look there; deleting it on the strength of this test
     * passing would remove a live guard.
     *
     * <p>
     * The {@code Location} names a link-local address on purpose: it is the destination the whole control exists to
     * keep unreachable, and it documents the shape of the attack even where this test cannot exercise it.
     */
    @Test
    void doesNotFollowARedirect() {
        server.expect(requestTo(WELL_KNOWN))
                .andRespond(withStatus(HttpStatus.FOUND).header("Location", "http://169.254.169.254/latest/meta-data"));

        assertThat(discovery.issuerAt(ISSUER)).isEmpty();

        server.verify();
    }

    /**
     * A host the customer named could otherwise stream for the whole read timeout onto this process's heap. The body
     * here is one byte over the ceiling and is refused rather than truncated into a parse failure.
     */
    @Test
    void refusesABodyOverTheSizeCeiling() {
        var padding = "x".repeat(64 * 1024);
        server.expect(requestTo(WELL_KNOWN)).andRespond(withSuccess(
                "{\"issuer\":\"" + ISSUER + "\",\"padding\":\"" + padding + "\"}", MediaType.APPLICATION_JSON));

        assertThat(discovery.issuerAt(ISSUER)).isEmpty();
    }

    /**
     * The property the ceiling actually buys, and the only one observable from outside: the read <em>stops</em>. The
     * two tests either side of this one cannot see it - an unbounded read of an over-sized body still ends in the same
     * empty answer, by way of the length check instead - so this counts the bytes the adapter pulls off the wire.
     *
     * <p>
     * The body is endless, which is what a hostile or broken host serves. It trips at a megabyte so that an unbounded
     * read fails this test rather than hanging it.
     */
    @Test
    void readsNoMoreThanTheCeilingOffTheWire() {
        var bytesRead = new AtomicLong();
        server.expect(requestTo(WELL_KNOWN)).andRespond(
                withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON).body(endlessBody(bytesRead)));

        assertThat(discovery.issuerAt(ISSUER)).isEmpty();

        assertThat(bytesRead.get()).isLessThanOrEqualTo(64 * 1024 + 1L);
    }

    private static Resource endlessBody(AtomicLong bytesRead) {

        var stream = new InputStream() {
            @Override
            public int read() throws IOException {
                if (bytesRead.incrementAndGet() > 1_000_000) {
                    throw new IOException("read past any ceiling this adapter could sanely have");
                }
                return 'x';
            }
        };
        return new InputStreamResource(stream) {
            @Override
            public long contentLength() {
                // Never consult the stream for a length: AbstractResource answers this by draining it.
                return -1;
            }
        };
    }

    /** A body just inside the ceiling is still read, so the refusal above is the ceiling and not the padding. */
    @Test
    void readsABodyThatFitsUnderTheSizeCeiling() {
        var document = "{\"issuer\":\"" + ISSUER + "\",\"padding\":\"%s\"}";
        var padding = "x".repeat(64 * 1024 - document.formatted("").getBytes(StandardCharsets.UTF_8).length);
        server.expect(requestTo(WELL_KNOWN))
                .andRespond(withSuccess(document.formatted(padding), MediaType.APPLICATION_JSON));

        assertThat(discovery.issuerAt(ISSUER)).contains(ISSUER);
    }

    /**
     * A real discovery document carries thirty-odd fields this has no interest in, and a provider is free to add more,
     * so an unknown one must never turn a good answer into a parse failure.
     */
    @Test
    void ignoresTheRestOfTheDiscoveryDocument() {
        server.expect(requestTo(WELL_KNOWN)).andRespond(withSuccess("{\"issuer\":\"" + ISSUER + "\",\"jwks_uri\":\""
                + ISSUER + "/certs\",\"response_types_supported\":[\"code\"]}", MediaType.APPLICATION_JSON));

        assertThat(discovery.issuerAt(ISSUER)).contains(ISSUER);
    }

    /**
     * The SSRF control, exercised with the address check on - the two tests here that run the production constructor's
     * behaviour rather than the test seam.
     *
     * <p>
     * The client is bound to a mock server carrying <strong>no expectations at all</strong>, which is what makes these
     * able to fail. A client bound to nothing would let a request that escaped the guard die of connection-refused or
     * an unknown host, {@link HttpOpenIdDiscovery} would swallow that as it swallows any transport failure, and the
     * assertion below would still pass - proving only that {@code localhost:443} is closed on this machine. An
     * unexpected request against this server raises an {@link AssertionError} instead, which is an {@link Error} and so
     * passes straight through the adapter's {@code catch (RuntimeException)}.
     */
    @Test
    void refusesADestinationThatResolvesOffThePublicInternet() {
        var guarded = guardedAgainstAnyRequestLeaving();

        assertThat(guarded.issuerAt("https://localhost/realms/staff")).isEmpty();

        server.verify();
    }

    /** There is nowhere to send the request, so it is refused rather than attempted and swallowed. */
    @Test
    void refusesAHostThatDoesNotResolve() {
        var guarded = guardedAgainstAnyRequestLeaving();

        assertThat(guarded.issuerAt("https://nothing.invalid/realms/staff")).isEmpty();

        server.verify();
    }

    /**
     * Rebinds {@link #server} to a client with the address check left on and no expectation recorded, so that any
     * request reaching the transport fails the test rather than being absorbed.
     */
    private HttpOpenIdDiscovery guardedAgainstAnyRequestLeaving() {

        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        return new HttpOpenIdDiscovery(builder.build(), MAPPER, true);
    }
}
