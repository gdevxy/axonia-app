package dev.axonia.broker.domain;

import java.time.Instant;
import java.util.List;

import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.identity.api.GraphConsent;
import dev.axonia.identity.api.IdpProvider;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

@Getter
@Builder(toBuilder = true)
@ToString
public class SsoConnectionRecord {

    private Long id;

    private String organizationId;
    private SsoProtocol protocol;
    private String displayName;
    private SsoConnectionStatus status;
    private List<String> emailDomains;
    private String keycloakIdpAlias;

    @Builder.Default
    private IdpProvider provider = IdpProvider.GENERIC_OIDC;

    private String aadTenantId;

    @Builder.Default
    private SsoConnectionHealth health = SsoConnectionHealth.UNKNOWN;
    private String healthDetail;
    private Instant healthCheckedAt;

    private GraphConsent graphConsent;
    private String graphConsentDetail;
    private Instant graphConsentCheckedAt;

    /**
     * When somebody Microsoft authenticated at {@link #aadTenantId} first signed in through this connection, cleared
     * whenever the connection is repointed at a different directory. Null means the tenant claim is still only an
     * assertion by the administrator who typed it, and no Microsoft Graph call is made against it - see
     * {@code EntraTenantProof}.
     */
    private Instant tenantProvedAt;

    /**
     * Which keys Keycloak validates this connection's assertions against, as a {@link SamlTrustRoot}, written by the
     * same save that hands Keycloak the configuration and null on OIDC and on a DRAFT. Not the same fact as
     * {@link #metadataConfirmedAt}: the sweep moves that without touching Keycloak.
     */
    private SamlTrustRoot samlTrustRoot;

    /**
     * The connection this one succeeds, and the window's end. Null on every connection nobody declared a succession
     * for, which is almost all of them.
     *
     * <p>
     * {@code successionClosesAt} is when the relaxation lapses on its own; {@code successionClosedAt} is when an
     * administrator ended it early. Either being past means the window is shut. Two columns rather than one because "it
     * ran its course" and "somebody stopped it" are different facts about a customer's migration, and the console says
     * which.
     */
    private Long succeedsConnectionId;

    private Instant successionClosesAt;

    private Instant successionClosedAt;

    /**
     * How many members the succession matched, kept once {@code SuccessionRetentionUnit} has deleted the rows that said
     * who they were. Null means those rows are still live and every count reads them directly.
     *
     * <p>
     * Non-null is therefore also the record that the purge has run, which is what keeps a second run from overwriting
     * the number with the zero its own first run left behind.
     */
    private Long successionMatchedTotal;

    /**
     * What the last brokered sign-in test through this connection said, and when. Distinct from {@link #health}, which
     * is broker configuration consistency: a connection can be provisioned perfectly and still sign nobody in.
     *
     * <p>
     * {@code lastTestDetail} holds a {@link ConnectionTestFailure} and nothing else - never an identity provider's own
     * words, which name people. Only {@code ConnectionTestUpdate} ever writes these three, and it carries the two
     * verdict values as enums so a message cannot reach the column in the first place.
     */
    private ConnectionTestOutcome lastTestOutcome;
    private ConnectionTestFailure lastTestDetail;
    private Instant lastTestAt;

    /**
     * Where this connection's identity provider says it lives, kept so the credentials step can be re-checked without
     * asking the administrator to retype it.
     *
     * <p>
     * The only two pieces of provider configuration this row holds, and both are public by construction: an OIDC issuer
     * is the URL a customer's own users are redirected to, and a SAML SSO destination is the URL their browser POSTs
     * to. Everything that is a credential - the OIDC client secret, the SAML signing keys - is still passed straight to
     * Keycloak and never persisted here, which is the rule {@code SsoConnectionService} states and this does not bend:
     * neither column can authenticate anything.
     *
     * <p>
     * {@code samlSsoUrl} carries a second meaning its name does not: its presence is the record that an IdP metadata
     * document was handed over and parsed. {@code SamlMetadataParser} refuses a document missing the SSO destination,
     * the entity id or the signing certificate, and it is the only writer, so a non-null value here witnesses all
     * three. That is what {@code ConnectionIssuerCheck} and the connection's {@code callbackHandedOver} both read.
     */
    private String oidcIssuer;
    private String samlSsoUrl;

    /**
     * Whether anything answered where {@link #oidcIssuer} / {@link #samlSsoUrl} say the provider lives, and when that
     * was last asked. Null means never asked - not "asked and got nothing", which is {@code false}. The distinction is
     * the whole point: the console ticks the credentials step from a check that ran, and an unreachable provider must
     * never be able to leave a tick behind by looking like an absent one.
     */
    private Boolean issuerReachable;
    private Instant issuerCheckedAt;

    /**
     * Where this connection's identity provider publishes its SAML metadata, handed to Keycloak as
     * {@code metadataDescriptorUrl} so that Keycloak, not axonia, keeps the signing certificates current.
     *
     * <p>
     * Derived from {@link #aadTenantId} for an Entra connection and never typed, because Keycloak makes the request
     * from inside the private network where {@code PublicAddresses} cannot see it. Supplied, and guarded, for a generic
     * SAML connection. Null means this connection still rests on a pasted document.
     */
    private String samlMetadataUrl;

    /**
     * Whether {@link #samlMetadataUrl} still answers, and when that was last asked and last confirmed.
     *
     * <p>
     * Null is "never asked", not "asked and got nothing", which is {@code false} - the same rule
     * {@link #issuerReachable} follows. {@code metadataCheckedAt} moves on every attempt and
     * {@code metadataConfirmedAt} only on a success, so a sweep that has stopped running ages the second without ever
     * asserting the first. Nothing here clears a working certificate: a URL that stops answering leaves the connection
     * exactly as it was.
     */
    private Boolean metadataReachable;
    private Instant metadataCheckedAt;
    private Instant metadataConfirmedAt;

    /**
     * The identifier of axonia's registration at the provider: the OIDC client id for an OIDC connection, and the same
     * Entra app registration's application id on the Entra SAML path, where it is half of the derived metadata URL.
     *
     * <p>
     * Not a secret, and stored for that reason: it rides in every authorization URL and sits on Entra's own overview
     * blade. The client SECRET is still never persisted here and still goes straight to Keycloak.
     */
    private String providerClientId;

    /**
     * When an administrator recorded that axonia's callback URL has been registered inside their identity provider.
     *
     * <p>
     * <strong>This is an assertion, not a check.</strong> Whether a redirect URI exists in somebody else's OIDC client
     * is not observable from here at all, so what is stamped is that a person said they had done it. The brokered
     * sign-in test one step later is what actually proves it, and it is the only thing that does. Never read this as
     * evidence about the customer's provider. Unused for SAML, whose equivalent fact really is checked: the metadata
     * came back, and {@link #samlSsoUrl} records that it did.
     */
    private Instant callbackAcknowledgedAt;

    /**
     * What axonia was told about this connection's client secret expiring, and the date when it was told one.
     *
     * <p>
     * An assertion by the administrator who minted the secret, not an observation. It goes stale silently if somebody
     * rotates the credential at the provider without telling axonia, and nothing here can detect that. What it can do
     * is refuse to claim a date for a credential it no longer holds: replacing the secret without restating the expiry
     * resets both to {@link SecretExpiry#UNKNOWN}.
     *
     * <p>
     * A database CHECK keeps the two in agreement, so no reader has to decide which half to believe.
     */
    @Builder.Default
    private SecretExpiry oidcSecretExpiry = SecretExpiry.UNKNOWN;
    private Instant oidcSecretExpiresAt;

    /**
     * Which expiry warning {@code SsoWatchUnit} has already sent for the credential currently named by
     * {@link #oidcSecretExpiry} / {@link #oidcSecretExpiresAt} - one of the values in {@code SsoWatchUnit}'s threshold
     * list, or null when none has gone out yet for this credential.
     *
     * <p>
     * Cleared unconditionally by {@link OidcCredentialSource#recordedOn} on every OIDC write, the same moment that
     * method settles the two fields above: a rotation is a new credential even when it happens to restate the same
     * expiry date, and a warning already sent about the previous one must not be read as covering it.
     */
    private Integer expiryWarnedThresholdDays;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version;
}
