package dev.axonia.broker.adapter.out.http;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import dev.axonia.broker.application.port.out.OpenIdDiscovery;
import dev.axonia.broker.application.port.out.OpenIdDiscovery.OpenIdProvider;
import dev.axonia.broker.configuration.SsoDiscoveryConfig;
import dev.axonia.shared.api.http.PublicAddresses;
import tools.jackson.databind.json.JsonMapper;

/**
 * Fetches an OpenID provider's own discovery document and hands back the issuer it declares.
 *
 * <p>
 * Every non-answer collapses to empty, the way {@link MicrosoftDiscoveryTenantDirectory} collapses its own: a 404 from
 * a host that serves something else at that path, a 500, a timeout, a body that is not JSON, a destination this
 * application refuses to fetch from at all. None of them is a reason to tell an administrator their provider answered.
 * Failing closed here costs a retry; failing open puts a tick beside credentials nothing ever reached.
 *
 * <p>
 * <strong>The destination is chosen by the customer</strong>, which is what makes this different from every other
 * outbound client in this module: Keycloak, Graph and the Microsoft login endpoint are all fixed hosts an operator
 * configured. Four constraints follow.
 *
 * <p>
 * The URL must be an absolute {@code https} one carrying no userinfo, matching what {@code SsoProviderConfigMapper}
 * already refuses to store. Every address its hostname resolves to must be publicly routable, asked of
 * {@link PublicAddresses} so that this and the write-path shape check cannot drift apart - that is the check that
 * closes SSRF, because a public hostname resolving to a private address can only be caught here. That check, and the
 * bounded read below, are shared with {@link SamlMetadataSource} through {@link OutboundFetchGuard}: a second
 * implementation of the same guard could drift from this one exactly as it could from the write-path shape check.
 * <strong>Redirects are refused</strong> by {@link SsoDiscoveryConfig}, which is the other half of the same control:
 * the address check can only see the host it was given, so a public host answering {@code 302 Location:
 * http://169.254.169.254/...} would walk straight past it if the transport chased the hop. And the answer is read onto
 * the heap only up to {@link #MAX_BODY_BYTES}, so a host that streams forever costs a bounded read rather than the
 * whole ten-second timeout's worth of bytes.
 *
 * <p>
 * <strong>Known limit</strong>, the same one {@code ClaimUrlPhotoSource} records: the address check and the connection
 * are two separate acts, so a host that resolves differently between them is not caught.
 */
@Component
public class HttpOpenIdDiscovery implements OpenIdDiscovery {

    private static final String WELL_KNOWN = "/.well-known/openid-configuration";

    /**
     * The hard ceiling on how much of a customer-chosen host's answer is read onto the heap.
     *
     * <p>
     * Generous by two orders of magnitude and still a ceiling: the discovery documents of the providers axonia
     * federates with run to a few kilobytes, Microsoft's included. Without one, a host the customer named could stream
     * for the whole ten-second read timeout - hundreds of megabytes on a fast link - and the only bound on it would be
     * how much heap this process has. Read from the stream rather than trusted from {@code Content-Length}, for the
     * reason {@code ClaimUrlPhotoSource} gives: a chunked response carries no length, and a declared one is the
     * sender's claim about itself.
     */
    private static final int MAX_BODY_BYTES = OutboundFetchGuard.DEFAULT_MAX_BODY_BYTES;

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final boolean rejectNonPublicAddresses;

    @Autowired
    HttpOpenIdDiscovery(@Qualifier("ssoDiscoveryRestClient") RestClient restClient, JsonMapper jsonMapper) {
        this(restClient, jsonMapper, true);
    }

    /**
     * The address check is switchable off for tests alone, exactly as {@code ClaimUrlPhotoSource} switches its own: a
     * {@code MockRestServiceServer} intercepts below the request factory, so nothing ever resolves the hostname a test
     * uses, and leaving the check on would make every test refuse its own fixture before reaching the mock. A test that
     * exercises the check itself leaves it on and binds a mock server with no expectations at all, so that a request
     * escaping the guard fails the test rather than dying quietly in {@link #fetch}'s catch.
     */
    HttpOpenIdDiscovery(RestClient restClient, JsonMapper jsonMapper, boolean rejectNonPublicAddresses) {
        this.restClient = restClient;
        this.jsonMapper = jsonMapper;
        this.rejectNonPublicAddresses = rejectNonPublicAddresses;
    }

    @Override
    public Optional<OpenIdProvider> providerAt(String issuer, String clientId) {

        return destinationFor(issuer, clientId).flatMap(this::fetch).map(Discovery::toProvider);
    }

    /**
     * Where the discovery document for {@code issuer} lives, or empty when this application will not fetch it.
     *
     * <p>
     * {@link MicrosoftAppDiscovery} has the last word on the address because which document a provider serves can
     * depend on who is asking. It narrows the URL only for a Microsoft login host, so the composition here stays the
     * one the specification gives.
     *
     * <p>
     * A null or blank {@code issuer} is not checked here: {@link OutboundFetchGuard#fetchableOrNull} already refuses
     * one, so a check here would be a second, redundant place for the same rule to drift from the one it mirrors.
     */
    private Optional<URI> destinationFor(String issuer, String clientId) {

        var uri = OutboundFetchGuard.fetchableOrNull(issuer, rejectNonPublicAddresses);
        if (uri == null) {
            return Optional.empty();
        }
        return Optional
                .of(MicrosoftAppDiscovery.forApplication(URI.create(withoutTrailingSlash(uri) + WELL_KNOWN), clientId));
    }

    /**
     * The spec composes the well-known URL by appending to the issuer, and an issuer written with a trailing slash
     * would otherwise produce a doubled one. A path segment is never removed - only the separator.
     */
    private static String withoutTrailingSlash(URI uri) {

        var url = uri.toString();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /**
     * A 3xx is not a 2xx, so a redirect ends here as "nothing usable answered" rather than being chased.
     * {@link SsoDiscoveryConfig} is what makes that true of the transport as well; this reads the hop the same way it
     * reads a 404.
     */
    private Optional<Discovery> fetch(URI uri) {

        try {
            return restClient.get().uri(uri)
                    .exchange((request, response) -> response.getStatusCode().is2xxSuccessful()
                            ? bounded(response.getBody())
                            : Optional.<Discovery>empty());
        } catch (RuntimeException unreachable) {
            return Optional.empty();
        }
    }

    /**
     * Reads at most {@link #MAX_BODY_BYTES} and parses what came back, answering empty for a body over the ceiling. One
     * extra byte is requested so that "exactly the ceiling" and "more than the ceiling" are distinguishable; a body
     * over it is truncated and unparseable anyway, and is refused explicitly rather than left to fail as bad JSON.
     *
     * <p>
     * The mapper is the application's own bean rather than a private one, so a discovery document is read with the same
     * configuration every other JSON in this application is. Its parse failures are unchecked and a read failure
     * becomes a {@code ResourceAccessException}, so both land in {@link #fetch}'s catch and answer empty.
     */
    private Optional<Discovery> bounded(InputStream body) throws IOException {

        var bytes = OutboundFetchGuard.boundedOrNull(body, MAX_BODY_BYTES);
        return bytes == null ? Optional.empty() : Optional.ofNullable(jsonMapper.readValue(bytes, Discovery.class));
    }

    /**
     * The four fields of the discovery document this reads, under the snake-case names the specification gives them.
     *
     * <p>
     * The unknown-property tolerance is declared on the type rather than relied upon from the mapper's configuration: a
     * real discovery document carries thirty-odd fields this has no interest in, and a provider is free to add more, so
     * a mapper configured to be strict must not be able to turn a perfectly good answer into a parse failure. Every
     * field may come back null for the same reason: nothing here is entitled to assume a stranger's JSON is complete.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Discovery(String issuer, @JsonProperty("authorization_endpoint") String authorizationEndpoint,
            @JsonProperty("token_endpoint") String tokenEndpoint, @JsonProperty("jwks_uri") String jwksUri) {

        OpenIdProvider toProvider() {

            return new OpenIdProvider(issuer, authorizationEndpoint, tokenEndpoint, jwksUri);
        }
    }
}
