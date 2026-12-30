package dev.axonia.broker.domain;

import java.time.Instant;
import java.util.List;

import dev.axonia.broker.api.ConnectionReadiness;
import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.identity.api.GraphConsent;
import dev.axonia.identity.api.IdpProvider;

/**
 * One SSO connection as an administrator sees it.
 *
 * <p>
 * {@code tenantProvedAt} is when somebody Microsoft authenticated at {@code aadTenantId} signed in through this
 * connection, and null until that has happened. It is carried to the console because it decides whether Microsoft Graph
 * is read at all, and because the reason it is null differs by protocol - an OIDC connection is waiting for a first
 * sign-in, a SAML one is waiting for nothing. Deriving that from {@code graphConsentDetail} instead would mean matching
 * prose across the API boundary; this is the fact the prose was written from.
 *
 * <p>
 * {@code emailDomains} is what the administrator typed, proved or not; {@code routedDomains} is the subset of it this
 * connection is actually routing sign-in for right now. On a healthy connection they are equal, and the console exists
 * for the cases where they are not: a domain can be typed and even proved yet still route nobody, either because its
 * proof arrived after the last write reached Keycloak, or because its proof lapsed and the row that remains is a
 * reservation rather than a route. Per domain, because per Organization the answer says nothing about which member
 * cannot sign in.
 *
 * <p>
 * {@code routes} is one {@link ConnectionRoute} per routed domain, with the alias serving it and that alias's own last
 * sign-in test. {@code routedDomains} is derived from it and stays on the wire because the console reads it; the two
 * can never disagree. {@code readiness} keeps reading the connection's own test: per-route proof is a fact about a row,
 * reported on the row.
 *
 * <p>
 * {@code lastTestOutcome}, {@code lastTestDetail} and {@code lastTestAt} are what the last brokered sign-in test said,
 * and null until one has been run. They answer a different question from {@code health}: health is whether Keycloak is
 * provisioned the way this connection says it should be, and a connection can pass that and still sign nobody in.
 * {@code lastTestDetail} is a {@link ConnectionTestFailure} name rather than a message, so the console renders its own
 * copy for it - see that enum for why the identity provider's own words may never be carried here.
 *
 * <p>
 * {@code readiness} is the headline: {@link ConnectionReadiness#of} derived from {@code status},
 * {@code lastTestOutcome} and {@code routedDomains} - the facts axonia actually checked - rather than read off
 * {@code health}, which only compares Keycloak's configuration against the spec this connection asked for and never
 * tries a credential.
 *
 * <p>
 * {@code issuerReachable} and {@code issuerCheckedAt} are what the last issuer check found, and they are the reason the
 * console never has to infer a step from what a form currently holds. {@code issuerReachable} is deliberately a boxed
 * {@link Boolean}: null is "never checked", false is "checked, and nothing usable answered", and collapsing the two
 * would let a provider that is merely down be indistinguishable from one nobody has asked about yet. What the check
 * consists of, and why it differs by protocol, is {@link dev.axonia.broker.application.ConnectionIssuerCheck
 * ConnectionIssuerCheck}'s to explain.
 *
 * <p>
 * {@code callbackHandedOver} is the one value here that is not uniformly a check, and a reader must not mistake it for
 * one. For SAML it is checked: the customer's IdP metadata came back and parsed, which is what handing the connection
 * over consists of on that protocol.
 *
 * <p>
 * For OIDC it has two grounds and they carry different weight. The weaker, and the only one available before a test has
 * run, is <strong>an administrator's recorded assertion</strong> that they registered axonia's callback URL inside
 * their own identity provider - something no request from here can observe, and a claim rather than a check. The
 * stronger is a <strong>passed brokered sign-in test</strong>: an OpenID provider refuses an unregistered
 * {@code redirect_uri} before it issues anything, so an identity that came back is proof the registration exists. A
 * reader deciding whether this value can be relied on has to ask which ground carries it, and {@code lastTestOutcome}
 * is what answers that.
 *
 * <p>
 * Derived rather than stored, by {@link ConnectionHandover}: from the metadata for SAML, and from the acknowledgement
 * stamp or a passed test for OIDC.
 *
 * <p>
 * {@code samlMetadataUrl} is where a SAML connection's identity provider publishes its metadata, and null for one
 * resting on a pasted document instead. {@code metadataReachable} is what was last found when that address was asked,
 * with the same boxed-{@link Boolean} rule as {@code issuerReachable}: null is "never asked", false is "asked, and
 * nothing usable answered". {@code metadataConfirmedAt} moves only on a success, so a watch that has stopped running
 * ages it without ever asserting a failure it never ran.
 *
 * <p>
 * <strong>{@code metadataCheckedAt} is sent, reversing the decision this javadoc used to record.</strong> It was held
 * back on the ground that nothing here answers a question {@code metadataConfirmedAt} does not already answer, and that
 * every field added is one more thing a stale worker deploy can fail to send. The first half turned out to be false the
 * moment the console gained a control that asks the address again: on a connection whose address has <em>never</em>
 * answered - the ordinary state of a SAML draft set up before sign-on was finished at the provider -
 * {@code metadataConfirmedAt} is null and stays null, {@code metadataReachable} is false and stays false, and a
 * re-check that ran and found nothing moves this column and nothing else. Without it the console can only say that the
 * address has not answered, never when it was last asked, so the control reads as though it did nothing at all. The
 * second half still holds and is the reason this is one column rather than three: it is stamped by every write that
 * asks, so an absent value means the row predates the asking rather than that a sender is stale.
 *
 * <p>
 * {@code providerClientId} is the identifier of axonia's registration at the provider, and it is carried here for the
 * reason it is stored at all: it is not a secret. One column, two protocols. On OIDC it is the client id, which rides
 * in every authorization URL and sits on the provider's own overview blade. On Entra over SAML it is the same app
 * registration's application id, which is half of the metadata address axonia derives - so a reader taking this for the
 * OIDC client id on a SAML row is reading the wrong thing. Either way showing it costs nothing and saves the console
 * from asking for it again every time the secret beside it is rotated. Null on a connection written before it was
 * persisted, which is not the same fact as a connection having no client.
 *
 * <p>
 * {@code oidcSecretExpiry} and {@code oidcSecretExpiresAt} are what axonia was told about the secret expiring, never
 * anything it observed. {@link SecretExpiry#UNKNOWN} is a real answer rather than a missing one, and it is reachable
 * both by a row written before the choice existed and by any write that replaces the secret without restating the
 * choice - so a reader must not treat it as a population that only shrinks. The secret itself is not here and must
 * never be: it is write-only, passed straight to Keycloak and stored on no row of ours.
 *
 * <p>
 * {@code samlTrustRoot} is which keys Keycloak validates a SAML connection against, and null for OIDC and for a DRAFT;
 * the console reads it beside {@code tenantProvedAt} to say whether a SAML sign-in can ever confirm the directory.
 *
 * <p>
 * {@code succession} is the window a customer opened declaring that people arriving here used to arrive through another
 * of their connections, and null on the great majority of connections, which never needed one. It stays non-null after
 * the window shuts, because a closed succession is still something the console has to be able to say happened, and
 * because the members it matched go on being listed underneath it.
 */
public record SsoConnection(Long id, String organizationId, SsoProtocol protocol, String displayName,
        SsoConnectionStatus status, List<String> emailDomains, String keycloakIdpAlias, IdpProvider provider,
        String aadTenantId, SsoConnectionHealth health, String healthDetail, Instant healthCheckedAt,
        GraphConsent graphConsent, String graphConsentDetail, Instant graphConsentCheckedAt, String graphConsentUrl,
        Instant tenantProvedAt, List<String> routedDomains, List<ConnectionRoute> routes,
        ConnectionTestOutcome lastTestOutcome, String lastTestDetail, Instant lastTestAt, ConnectionReadiness readiness,
        Boolean issuerReachable, Instant issuerCheckedAt, boolean callbackHandedOver, String samlMetadataUrl,
        Boolean metadataReachable, Instant metadataConfirmedAt, Instant metadataCheckedAt, String providerClientId,
        SecretExpiry oidcSecretExpiry, Instant oidcSecretExpiresAt, SamlTrustRoot samlTrustRoot,
        ConnectionSuccession succession) {
}
