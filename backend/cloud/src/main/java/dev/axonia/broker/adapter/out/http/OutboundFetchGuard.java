package dev.axonia.broker.adapter.out.http;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.UnknownHostException;

import dev.axonia.shared.api.http.PublicAddresses;

/**
 * The SSRF guard shared by every client this application points at a URL a customer supplied rather than an operator
 * configured.
 *
 * <p>
 * {@link HttpOpenIdDiscovery} and {@link SamlMetadataSource} both fetch a document from a destination a customer's
 * administrator chose, and both need the same three things checked before a request leaves: the URL is an absolute
 * {@code https} one carrying no userinfo, every address its hostname resolves to is publicly routable, and the body
 * read back is bounded so a host that streams forever costs a fixed number of bytes rather than the whole read
 * timeout's worth. Two independent implementations of that guard could drift out of step with each other and with
 * {@code SsoProviderConfigMapper}'s write-path shape check silently, so it lives here once and both callers ask it the
 * same question.
 *
 * <p>
 * What each caller does about a host that will not resolve at all is theirs, not this class's: both refuse it, because
 * there is nowhere to send the request, which is what {@link #fetchableOrNull} already does by treating "does not
 * resolve" the same as "resolves off the public internet".
 */
public final class OutboundFetchGuard {

    /**
     * The default ceiling on how much of a customer-chosen host's answer is read onto the heap, shared so neither
     * caller has to restate the number. Generous by two orders of magnitude and still a ceiling: an OpenID discovery
     * document and a SAML federation metadata document both run to a few kilobytes in practice, Microsoft's included.
     */
    static final int DEFAULT_MAX_BODY_BYTES = 64 * 1024;

    private OutboundFetchGuard() {
    }

    /**
     * {@code url} if it is fetchable, {@code null} otherwise. A null or blank URL, a malformed one, a non-{@code https}
     * one, one with no host, one carrying credentials and one resolving off the public internet are all the same answer
     * to a caller - this application does not fetch it - so they share one return.
     *
     * <p>
     * The null-and-blank check and the stripping live here rather than in either caller, deliberately: both
     * {@link HttpOpenIdDiscovery} and {@link SamlMetadataSource} are ports documented to collapse every non-answer to
     * empty rather than throw, and a customer connection can carry a null or blank URL for the field either one reads -
     * {@code SsoConnectionRecord.samlMetadataUrl} is nullable. Putting the check here once means neither caller has to
     * restate it to stay honest about that promise, and {@link HttpOpenIdDiscovery#destinationFor}'s own former
     * null-and-blank check was removed as redundant once this one covered it - it was never a second, divergent
     * implementation, just a guard this one now makes unnecessary.
     *
     * <p>
     * The address check is switchable off for tests alone: a {@code MockRestServiceServer} intercepts below the request
     * factory, so nothing ever resolves the hostname a test uses, and leaving the check on would make every test refuse
     * its own fixture before reaching the mock.
     */
    static URI fetchableOrNull(String url, boolean rejectNonPublicAddresses) {

        if (url == null || url.isBlank()) {
            return null;
        }
        URI uri;
        try {
            uri = URI.create(url.strip());
        } catch (IllegalArgumentException notAUri) {
            return null;
        }
        var fetchable = "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                && addressIsPublic(uri.getHost(), rejectNonPublicAddresses);
        return fetchable ? uri : null;
    }

    private static boolean addressIsPublic(String host, boolean rejectNonPublicAddresses) {

        if (!rejectNonPublicAddresses) {
            return true;
        }
        try {
            return PublicAddresses.isPublicHost(host);
        } catch (UnknownHostException notResolvable) {
            return false;
        }
    }

    /**
     * Reads at most {@code maxBodyBytes} off {@code body}, answering {@code null} for a body over that ceiling rather
     * than truncating it into a parse failure. One extra byte is requested so that "exactly the ceiling" and "more than
     * the ceiling" are distinguishable.
     */
    static byte[] boundedOrNull(InputStream body, int maxBodyBytes) throws IOException {

        var bytes = body.readNBytes(maxBodyBytes + 1);
        return bytes.length > maxBodyBytes ? null : bytes;
    }
}
