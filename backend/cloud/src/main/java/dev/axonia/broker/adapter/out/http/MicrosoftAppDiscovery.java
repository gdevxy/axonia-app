package dev.axonia.broker.adapter.out.http;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.util.StringUtils;

import dev.axonia.broker.domain.EntraTenantBinding;

/**
 * Microsoft's discovery document is not the same for every client, and this asks for the one belonging to a single app
 * registration.
 *
 * <p>
 * An app registration carrying a custom signing key - what Entra gives an application the moment a claims-mapping
 * policy touches it - is signed with a key published in exactly one place: the JWKS named by the discovery document
 * fetched with that application's id. The generic document names the directory's own key set, which does not contain
 * it. A broker handed the generic {@code jwks_uri} therefore fetches five perfectly valid keys, finds none of them
 * signed the token in its hand, and refuses a sign-in that was entirely correct.
 *
 * <p>
 * Measured against a live directory on 2026-09-06: {@code .../discovery/v2.0/keys} answered five keys, the token's
 * {@code kid} was in none of them, and {@code .../discovery/v2.0/keys?appid=<client id>} answered that one key alone.
 * Keycloak logged {@code PublicKey wasn't found in the storage} and {@code token signature validation failed}.
 *
 * <p>
 * Asking with the application's id is safe for an application that has no custom signing key: Microsoft then answers
 * the directory's ordinary keys, and the issuer and both endpoints are identical either way. Only {@code jwks_uri}
 * changes. The commercial-cloud host check is {@link EntraTenantBinding}'s, so this cannot accept a Microsoft host the
 * rest of the module rejects, and no other provider is ever sent a parameter it did not ask for.
 */
public final class MicrosoftAppDiscovery {

    private static final String APPLICATION = "appid";

    private MicrosoftAppDiscovery() {
    }

    /**
     * The same well-known URL, narrowed to one application where the provider understands that, and untouched
     * everywhere else.
     */
    static URI forApplication(URI wellKnown, String clientId) {

        if (!StringUtils.hasText(clientId) || !EntraTenantBinding.isMicrosoftLoginHost(wellKnown)) {
            return wellKnown;
        }
        var encoded = URLEncoder.encode(clientId.strip(), StandardCharsets.UTF_8);
        return URI.create(wellKnown + "?" + APPLICATION + "=" + encoded);
    }
}
