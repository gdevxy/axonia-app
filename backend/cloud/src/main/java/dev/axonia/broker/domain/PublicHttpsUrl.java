package dev.axonia.broker.domain;

import java.net.URI;
import java.net.UnknownHostException;

import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.shared.api.http.PublicAddresses;

/**
 * The shape rules a customer-supplied URL has to satisfy before this application stores one that something will later
 * dereference: an absolute {@code https} URL, no embedded credentials, and a public host.
 *
 * <p>
 * Stated once, here, because three write paths need exactly these rules and a second copy of them is how they would
 * drift apart. {@code SsoProviderConfigMapper} applies them to an OIDC connection's issuer,
 * {@code SamlMetadataUrlSource} to a SAML connection's metadata descriptor URL, and {@code OidcBrokerEndpoints} to the
 * three endpoints the provider at that issuer publishes about itself. {@code OidcBrokerConfigAssertions} asks the same
 * rules of what Keycloak is holding afterwards, through {@link #violationOf}.
 *
 * <p>
 * The URLs that need this most are the ones <strong>Keycloak</strong>, not axonia, dereferences: a SAML connection's
 * descriptor URL, and an OIDC provider's token and key-set endpoints. Keycloak fetches all three from inside the
 * private network, where {@link PublicAddresses} never sees the request and {@code OutboundFetchGuard} - which protects
 * axonia's own fetch - is not in the path at all. Those URLs therefore have no runtime control behind them, and this
 * write-path check is the only one they ever get.
 *
 * <p>
 * A private or loopback address is refused, and so is userinfo: no legitimate provider address carries embedded
 * credentials. The scheme comparison is case-insensitive, per RFC 3986.
 *
 * <p>
 * The host is judged by {@link PublicAddresses#isPublicHost}, against every address it resolves to at the moment of
 * this write. A record that changes afterwards is beyond a write-path check by construction. For axonia's own fetches
 * {@code OutboundFetchGuard} asks the same question again before a byte leaves; for a URL Keycloak fetches there is no
 * second check.
 */
public final class PublicHttpsUrl {

    private PublicHttpsUrl() {
    }

    /**
     * Refuses {@code url} unless it satisfies all three rules.
     *
     * @param code
     *            the domain error code the refusal carries, so each caller keeps its own.
     * @param what
     *            how the refused value is named back to the caller, so a message points at the field that was wrong.
     */
    public static void require(String url, String code, String what) {

        var violation = violationOf(url, what);
        if (violation != null) {
            throw new ValidationException(code, violation);
        }
    }

    /**
     * The same three rules, answered rather than thrown: the message naming what is wrong with {@code url}, or null
     * when nothing is.
     *
     * <p>
     * Exists because {@code BrokerConfigAssertions} asks the same question of a URL <em>read back out of Keycloak</em>
     * and has to answer with a {@code ConnectionCheck} rather than an exception. Stating the rule twice is what the
     * whole of this class exists to avoid, so the second caller reuses this one and only decides what to do with the
     * answer.
     */
    public static String violationOf(String url, String what) {

        var uri = absoluteHttpsOrNull(url);
        if (uri == null) {
            return what + " must be an absolute https URL.";
        }
        if (uri.getUserInfo() != null) {
            return what + " must not carry userinfo credentials.";
        }
        if (!isOnAPublicHost(uri.getHost())) {
            return what + " must be on a publicly reachable host.";
        }
        return null;
    }

    /**
     * Split out of {@link #violationOf} to keep its cyclomatic complexity down: the two failure modes here
     * (unparseable, wrong scheme or no host) both report the same message, so folding them back in would only regress
     * complexity without adding a behaviourally distinct case.
     */
    private static URI absoluteHttpsOrNull(String url) {

        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException notAUri) {
            return null;
        }
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null ? uri : null;
    }

    /**
     * This can cost one DNS lookup, once per SSO connection write. A host that does not resolve is not refused: failing
     * a connection write on a DNS blip would be the wrong direction to be wrong in.
     */
    private static boolean isOnAPublicHost(String host) {

        try {
            return PublicAddresses.isPublicHost(host);
        } catch (UnknownHostException notResolvable) {
            return true;
        }
    }
}
