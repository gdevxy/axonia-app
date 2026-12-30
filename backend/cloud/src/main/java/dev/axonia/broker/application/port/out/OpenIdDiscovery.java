package dev.axonia.broker.application.port.out;

import java.util.Optional;

/**
 * Outbound port for the question "does an OpenID provider actually answer at this issuer?".
 *
 * <p>
 * Every OpenID Connect provider publishes a discovery document at {@code {issuer}/.well-known/openid-configuration},
 * and the document names the issuer it belongs to. Fetching it is the cheapest honest check that the credentials an
 * administrator typed point at a real provider rather than at a typo: it needs no client secret, no user, and no
 * cooperation from the customer beyond having configured their provider at all.
 *
 * <p>
 * The issuer is chosen by whoever is configuring the connection, so it is a server-side fetch of an
 * attacker-influenceable URL. Every implementation therefore bounds how long the lookup may take and refuses a
 * destination that resolves outside the public address ranges, for the reason
 * {@code SsoProviderConfigMapper#validateIssuer} sets out at length - that method's shape check was written as the
 * precondition for this port existing, and it says in terms that the fetch itself has to block private addresses at
 * connect time because a public hostname resolving to a private one cannot be caught before the fetch.
 *
 * <p>
 * A verdict this port serves is rendered to an administrator as "checked", so an implementation must never let a
 * transport failure read as an answer: an unreachable provider answers empty, exactly as
 * {@link MicrosoftTenantDirectory} does, and never the issuer that was asked about.
 */
public interface OpenIdDiscovery {

    /**
     * What the discovery document at {@code issuer} declares to the client registered as {@code clientId}, or empty
     * when nothing usable came back - no document, a refusal, a malformed answer, a destination policy refuses, or a
     * lookup that could not be completed at all. Never null.
     *
     * <p>
     * Deliberately returns what the provider said rather than a boolean. Whether the issuer in it is the issuer the
     * caller asked about is a domain judgement about the connection being checked, not a transport concern, so it
     * belongs to the caller.
     *
     * <p>
     * A discovery document is usually the same for every client, and most providers ignore {@code clientId} entirely.
     * Microsoft Entra does not: an app registration with a custom signing key publishes that key in the document
     * fetched for that registration and nowhere else, so a broker handed the generic one refuses every token the
     * application signs. Null says the caller holds no client, which is honest for a check that only wants the issuer
     * back - the issuer is the same in both documents.
     */
    Optional<OpenIdProvider> providerAt(String issuer, String clientId);

    /** The issuer alone, for {@code ConnectionIssuerCheck}, which only ever asked that and holds no client. */
    default Optional<String> issuerAt(String issuer) {

        return providerAt(issuer, null).map(OpenIdProvider::issuer);
    }

    /**
     * The handful of fields axonia reads out of a discovery document, out of the thirty-odd a real one carries.
     *
     * <p>
     * The endpoints are here because Keycloak's Admin API stores an identity provider's configuration exactly as it is
     * given and performs no discovery of its own - the "Import from URL" button in its own console does the fetch
     * client-side and fills the fields in before the write. A connection provisioned without them is not a connection
     * that merely lacks a nicety: {@code AbstractOAuth2IdentityProvider.createAuthorizationUrl} calls
     * {@code UriBuilder.fromUri(null)} and the sign-in dies with {@code couldNotSendAuthenticationRequestMessage}
     * before the customer's provider is ever contacted. That is what shipped, and no test caught it because every
     * broker-login test drives {@code customer-acme}, an identity provider written by hand into the realm import file
     * with all of these already set.
     *
     * <p>
     * Any field may be null: a document is a stranger's JSON and is read as such. What is done about an absent one is
     * {@code SsoProviderConfigMapper}'s judgement, not this port's.
     */
    record OpenIdProvider(String issuer, String authorizationEndpoint, String tokenEndpoint, String jwksUri) {
    }
}
