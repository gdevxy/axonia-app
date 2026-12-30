package dev.axonia.broker.adapter.out.http;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.EntraTenantGuard;
import dev.axonia.broker.application.SamlMetadataParser;
import dev.axonia.broker.application.SamlMetadataParser.SamlIdpMetadata;
import dev.axonia.broker.application.SamlMetadataUrlSource;
import dev.axonia.broker.application.SsoProviderConfigMapper;
import dev.axonia.broker.application.port.out.SamlMetadataDocuments;
import dev.axonia.broker.domain.BadSsoMetadataException;
import dev.axonia.broker.domain.PublicHttpsUrl;
import dev.axonia.shared.api.http.PublicAddresses;

/**
 * Fetches a SAML identity provider's own federation metadata document from a URL a connection carries, and parses it.
 *
 * <p>
 * The checks applied here - an absolute {@code https} URL carrying no userinfo, every address its hostname resolves to
 * publicly routable, redirects refused by the {@code ssoDiscoveryRestClient} transport this class shares with
 * {@link HttpOpenIdDiscovery}, and the body read onto the heap only up to a bounded ceiling - live in the shared
 * {@link OutboundFetchGuard} rather than here.
 *
 * <p>
 * They are no longer the only checks a customer-supplied metadata URL meets. {@link PublicHttpsUrl}, reached from
 * {@link SamlMetadataUrlSource}, is the write-path shape check that used to be missing, and it is the one that matters:
 * <strong>Keycloak</strong>, not axonia, fetches a stored descriptor URL, from inside the private network where
 * {@link PublicAddresses} never sees the request and nothing below is in the path. It states the same three rules by
 * calling the same code rather than by restating them, so the two cannot drift, exactly as
 * {@code SsoProviderConfigMapper#validateIssuer} and {@link HttpOpenIdDiscovery} already have to agree today.
 *
 * <p>
 * Every non-answer collapses to {@link Optional#empty()}: a null or blank URL, a non-2xx response, a body over the
 * ceiling, a document {@link SamlMetadataParser} refuses as malformed or incomplete, a destination this application
 * refuses to fetch from at all, an unreachable host. None of them is a reason to tell an administrator their identity
 * provider answered.
 */
@Component
public class SamlMetadataSource implements SamlMetadataDocuments {

    private static final SamlMetadataParser PARSER = new SamlMetadataParser();

    private final RestClient restClient;
    private final boolean rejectNonPublicAddresses;

    @Autowired
    public SamlMetadataSource(@Qualifier("ssoDiscoveryRestClient") RestClient restClient) {
        this(restClient, true);
    }

    /**
     * The address check is switchable off for tests alone, exactly as {@link HttpOpenIdDiscovery}'s is: a
     * {@code MockRestServiceServer} intercepts below the request factory, so nothing ever resolves the hostname a test
     * uses, and leaving the check on would make every test refuse its own fixture before reaching the mock. A test that
     * exercises the check itself leaves it on and binds a mock server with no expectations at all, so that a request
     * escaping the guard fails the test rather than dying quietly in {@link #fetchFrom}'s catch.
     */
    SamlMetadataSource(RestClient restClient, boolean rejectNonPublicAddresses) {
        this.restClient = restClient;
        this.rejectNonPublicAddresses = rejectNonPublicAddresses;
    }

    /**
     * The metadata at {@code url}, or empty when {@code url} is null or blank, this application will not fetch it, or
     * nothing usable answered. A null {@code url} is expected rather than exceptional: {@code saml_metadata_url} is a
     * nullable column, and a connection provisioned by pasted metadata rather than a descriptor URL carries none.
     */
    @Override
    public Optional<SamlIdpMetadata> fetch(String url) {

        return fetchDocument(url).flatMap(SamlMetadataSource::parsedOrEmpty);
    }

    /**
     * The same fetch, answering with the document itself rather than with what {@link SamlMetadataParser} makes of it -
     * but only when that document really is usable SAML metadata.
     *
     * <p>
     * A write needs the document, not the parse. {@link SsoProviderConfigMapper} reads a descriptor-URL connection's
     * {@code idpEntityId} and {@code singleSignOnServiceUrl} out of the same document a pasted connection carries, so
     * handing it one keeps a single SAML branch there instead of a second one fed from parsed values.
     *
     * <p>
     * <strong>The parse still happens here, and its result is the filter.</strong> The document is handed onward to a
     * caller that will parse it, and every one of those callers throws on a document it cannot read -
     * {@link SsoProviderConfigMapper} and {@link EntraTenantGuard} both do. Answering with a body that is not metadata
     * would therefore turn a 200 carrying an HTML error page, a proxy interstitial or a captive-portal login into a
     * failed configuration write, which is the one thing this port exists never to do. Refusing it here keeps every
     * non-answer collapsed to {@link Optional#empty()}, exactly as {@link #fetch} does, and makes "answered" mean
     * <em>served usable metadata</em> rather than merely <em>returned 200</em>.
     */
    @Override
    public Optional<String> fetchUsableDocument(String url) {

        return fetchDocument(url).filter(document -> parsedOrEmpty(document).isPresent());
    }

    /** The raw body, with no judgement about what it contains. Both public answers are built from this one. */
    private Optional<String> fetchDocument(String url) {

        var uri = OutboundFetchGuard.fetchableOrNull(url, rejectNonPublicAddresses);
        return uri == null ? Optional.empty() : fetchFrom(uri);
    }

    /**
     * A document {@link SamlMetadataParser} refuses as malformed or incomplete is "nothing usable answered" rather than
     * a failure: a customer's identity provider serving a broken document is not a reason to throw at the caller.
     */
    private static Optional<SamlIdpMetadata> parsedOrEmpty(String document) {

        try {
            return Optional.of(PARSER.parse(document));
        } catch (BadSsoMetadataException notMetadata) {
            return Optional.empty();
        }
    }

    /**
     * A 3xx is not a 2xx, so a redirect ends here as "nothing usable answered" rather than being chased, the same way
     * {@link HttpOpenIdDiscovery#fetch} reads one.
     */
    private Optional<String> fetchFrom(URI uri) {

        try {
            return restClient.get().uri(uri)
                    .exchange((request, response) -> response.getStatusCode().is2xxSuccessful()
                            ? bounded(response.getBody())
                            : Optional.<String>empty());
        } catch (RuntimeException unreachable) {
            return Optional.empty();
        }
    }

    /**
     * Reads the body under {@link OutboundFetchGuard}'s ceiling, answering empty for a body over it rather than
     * throwing: an identity provider serving something enormous is the same "nothing usable answered" every other
     * non-answer collapses to.
     */
    private static Optional<String> bounded(InputStream body) throws IOException {

        var bytes = OutboundFetchGuard.boundedOrNull(body, OutboundFetchGuard.DEFAULT_MAX_BODY_BYTES);
        return bytes == null ? Optional.empty() : Optional.of(new String(bytes, StandardCharsets.UTF_8));
    }
}
