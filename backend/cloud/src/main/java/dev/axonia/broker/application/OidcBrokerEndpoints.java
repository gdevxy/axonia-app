package dev.axonia.broker.application;

import java.util.LinkedHashMap;
import java.util.Map;

import dev.axonia.broker.application.port.out.OpenIdDiscovery;
import dev.axonia.broker.application.port.out.OpenIdDiscovery.OpenIdProvider;
import dev.axonia.broker.domain.PublicHttpsUrl;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;

/**
 * The endpoints Keycloak brokers an OIDC connection through, taken from the provider's own discovery document.
 *
 * <p>
 * Keycloak performs no discovery of its own. Its Admin API stores an identity provider's configuration exactly as it is
 * handed over, and the "Import from URL" button in its own console does the fetch client-side and fills the fields in
 * before the write. Without these keys {@code AbstractOAuth2IdentityProvider.createAuthorizationUrl} reaches
 * {@code UriBuilder.fromUri(null)} and every brokered sign-in dies with
 * {@code couldNotSendAuthenticationRequestMessage} before the customer's provider is contacted at all. Measured against
 * a running Keycloak: a connection created through the console held {@code issuer}, {@code clientId},
 * {@code clientSecret} and {@code defaultScope}, and nothing else.
 *
 * <p>
 * No broker-login test caught it, because they all drive {@code customer-acme} - an identity provider written by hand
 * into {@code axonia-dev-realm.json} with every key below already set. What closes that gap is a test asserting on the
 * configuration this produces, not another one signing in through the fixture.
 *
 * <p>
 * Its own class rather than two more methods on {@link SsoProviderConfigMapper}: that class sits at its cyclomatic
 * complexity cap, and the question here - what a stranger's discovery document contributes - is a different one from
 * the mapper's, which is what an administrator typed.
 */
public final class OidcBrokerEndpoints {

    /**
     * The domain error code a refused endpoint carries. Its own rather than {@code SSO_ISSUER_INVALID}: the issuer is a
     * field an administrator typed and can correct, while these three are what the provider at that issuer publishes
     * about itself, and a caller distinguishing the two can say so.
     */
    static final String ENDPOINT_INVALID = "SSO_DISCOVERY_ENDPOINT_INVALID";

    private static final String AUTHORIZATION_ENDPOINT = "The authorization endpoint published at this connection's "
            + "issuer";
    private static final String TOKEN_ENDPOINT = "The token endpoint published at this connection's issuer";
    private static final String KEY_SET = "The key set address published at this connection's issuer";

    private OidcBrokerEndpoints() {
    }

    /**
     * What the provider at this connection's issuer publishes about itself, or null when there is nothing to ask or
     * nothing usable answered.
     *
     * <p>
     * A second fetch of the same well-known URL {@link ConnectionIssuerCheck} reaches on the same write, and left as
     * two on purpose: the check answers a question about the connection and stamps a verdict on the row, this answers a
     * question about what Keycloak is handed, and the check has to keep working on the re-check button, which performs
     * no write at all. A connection write is a rare, already multi-request operation.
     */
    public static OpenIdProvider discover(OpenIdDiscovery discovery, SsoProtocol protocol, SsoProviderConfig config) {

        if (protocol != SsoProtocol.OIDC || config.oidc() == null) {
            return null;
        }
        return discovery.providerAt(config.oidc().issuer(), config.oidc().clientId()).orElse(null);
    }

    /**
     * The Keycloak configuration keys a discovered provider contributes, and an empty map when none did.
     *
     * <p>
     * {@code validateSignature} is security-critical and is asserted for the same reason
     * {@link SsoProviderConfigMapper} asserts the SAML one: Keycloak defaults it to false, so without it the broker
     * accepts an ID token whose signature it never checked. It is only claimed alongside the JWKS URL that makes
     * checking possible, because claiming validation against keys Keycloak has no way to fetch would refuse every token
     * and read as the customer's fault.
     *
     * <p>
     * <strong>Every endpoint taken from the document goes through {@link PublicHttpsUrl}, the same rule the issuer
     * itself goes through.</strong> A discovery document is a stranger's JSON, reached at an address an administrator
     * chose, so its contents are attacker-authorable by anyone who can create a connection; and two of these three are
     * addresses <em>Keycloak</em> dereferences - the token POST and the key-set GET - from inside the private network,
     * where {@code PublicAddresses} never sees the request and {@code OutboundFetchGuard}, which protects axonia's own
     * fetches, is not in the path at all. Copying them over unchecked hands whoever wrote the document the scheme, host
     * and port of a request made from inside this deployment. The write-path check is the only one those two ever get,
     * exactly as ADR-0040 records for the SAML descriptor URL, and it carries the same residual: the check and
     * Keycloak's fetch are separate acts, so a host that resolves differently between them is not caught.
     *
     * <p>
     * The rule is deliberately <em>not</em> "the endpoints must live on the issuer's host", which would be tighter and
     * would break a provider axonia ships support for. Measured on 2026-09-10, Google's own document declares issuer
     * {@code https://accounts.google.com}, token endpoint {@code https://oauth2.googleapis.com/token} and key set
     * {@code https://www.googleapis.com/oauth2/v3/certs} - three hosts, and not even one registrable domain between
     * them. Public reachability is the strongest rule a generic OIDC connection can be held to.
     *
     * <p>
     * A refusal rather than a dropped key, which is the opposite of what an absent endpoint gets. An absent one leaves
     * the key out and the connection saved, because a provider that is briefly down must not cost an administrator the
     * connection they were part-way through configuring - the issuer check stamped by the same write is what reports
     * it. A document that answered and named an address off the public internet is not an outage: it is a deterministic
     * fault in what that provider publishes, no re-save will fix it, and dropping the key silently would leave a
     * connection that cannot sign anyone in with nothing pointing at why.
     */
    public static Map<String, String> of(OpenIdProvider discovered) {

        var keys = new LinkedHashMap<String, String>();
        if (discovered == null) {
            return keys;
        }
        putIfPresent(keys, "authorizationUrl", discovered.authorizationEndpoint(), AUTHORIZATION_ENDPOINT);
        putIfPresent(keys, "tokenUrl", discovered.tokenEndpoint(), TOKEN_ENDPOINT);
        if (isPresent(discovered.jwksUri())) {
            PublicHttpsUrl.require(discovered.jwksUri(), ENDPOINT_INVALID, KEY_SET);
            keys.put("jwksUrl", discovered.jwksUri());
            keys.put("useJwksUrl", "true");
            keys.put("validateSignature", "true");
        }
        return keys;
    }

    private static void putIfPresent(Map<String, String> keys, String key, String value, String what) {

        if (isPresent(value)) {
            PublicHttpsUrl.require(value, ENDPOINT_INVALID, what);
            keys.put(key, value);
        }
    }

    private static boolean isPresent(String value) {

        return value != null && !value.isBlank();
    }
}
