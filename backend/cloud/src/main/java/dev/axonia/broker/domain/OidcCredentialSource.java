package dev.axonia.broker.domain;

import java.time.Instant;

import dev.axonia.shared.api.error.ValidationException;

/**
 * Who decides what a connection row records about its OIDC credential: the client id it names, and what the caller said
 * about the secret expiring.
 *
 * <p>
 * The client secret itself is still never persisted, and nothing here changes that. What is written is the half of the
 * credential that is not a secret at all - the client id rides in every authorization URL - and an assertion about the
 * secret's lifetime that came from the administrator rather than from the provider.
 *
 * <p>
 * <strong>An unstated expiry clears the row to {@link SecretExpiry#UNKNOWN} rather than being refused.</strong> A write
 * that carries a secret and says nothing about it has told axonia nothing, and "nobody told axonia" is exactly the
 * state {@code UNKNOWN} exists to hold. Carrying the previous date across would be the one thing the column must never
 * do: claim a date for a credential the row no longer holds, since every OIDC write replaces the secret. Asking for the
 * choice is the console form's job, where the administrator is looking at the provider's own expiry screen; refusing it
 * here would refuse an API body that is honest about knowing nothing.
 *
 * <p>
 * What is refused is a body that contradicts itself: {@code DATED} carrying no date, and a date carried without
 * {@code DATED}. Neither is an absent field, and both would otherwise reach the database CHECK
 * {@code sso_connection_secret_expiry_agrees_with_its_date} and surface as an opaque integrity violation instead of a
 * message naming the field.
 *
 * <p>
 * Its own type rather than a private method on {@code SsoConnectionService}, for the reason
 * {@link LiveConnectionGuard}'s javadoc records: that service sits on PMD's class-level {@code CyclomaticComplexity}
 * threshold of 40 exactly, and anything conditional added to it fails {@code mvn verify} - which a focused
 * {@code -Dtest=} run never reaches. It is also the module's established shape for a write-time rule, beside
 * {@link OidcIssuerSource}, {@code SamlMetadataUrlSource}, {@code EntraTenantGuard} and {@code DuplicateAliasGuard}.
 *
 * <p>
 * Stateless and static, like {@link OidcIssuerSource} and {@link LiveConnectionGuard}, so the service's constructor is
 * unchanged and no caller has to mock a decision that depends on nothing but its arguments.
 */
public final class OidcCredentialSource {

    private static final String INVALID = "SSO_SECRET_EXPIRY_INVALID";

    private OidcCredentialSource() {
    }

    /**
     * The entity a write persists, with both credential facts settled. A SAML write is handed back untouched:
     * {@code provider_client_id} is the Entra application id on that path and {@code SsoConnectionService} has already
     * written it from the resolved descriptor, which is a different fact about a different registration.
     *
     * <p>
     * Call it after {@code SsoConnectionService#withDescriptor}, which writes the same column from the SAML side. The
     * order is what makes one column serve both protocols without either path overwriting the other's answer.
     *
     * <p>
     * Also clears {@code expiryWarnedThresholdDays} unconditionally, every time this runs: every OIDC write replaces
     * the secret, so the credential a standing warning describes is always gone by the time this method returns,
     * whether or not the restated expiry happens to name the same date. {@code SsoWatchUnit} is what sets the field
     * again, and only once a fresh tick decides the new credential is close enough to warn about.
     *
     * @param config
     *            the config {@link OidcIssuerSource#resolvedInto} has already settled, so that an Entra connection is
     *            read here with its derived issuer and, more to the point, with the expiry the body stated carried
     *            through that rewrite.
     */
    public static SsoConnectionRecord recordedOn(SsoConnectionRecord entity, SsoProtocol protocol,
            SsoProviderConfig config) {

        if (protocol != SsoProtocol.OIDC || config.oidc() == null) {
            return entity;
        }
        var oidc = config.oidc();
        var expiry = statedExpiry(oidc.secretExpiry(), oidc.secretExpiresAt());
        return entity.toBuilder().providerClientId(oidc.clientId()).oidcSecretExpiry(expiry)
                .oidcSecretExpiresAt(oidc.secretExpiresAt()).expiryWarnedThresholdDays(null).build();
    }

    /**
     * What the body said, or {@code UNKNOWN} where it said nothing, once the pair has been checked for agreeing with
     * itself. The date is written unchanged by the caller rather than being blanked defensively: a non-null date that
     * is not accompanied by {@code DATED} never gets past this method.
     */
    private static SecretExpiry statedExpiry(SecretExpiry stated, Instant expiresAt) {

        var expiry = stated != null ? stated : SecretExpiry.UNKNOWN;
        if (expiry == SecretExpiry.DATED && expiresAt == null) {
            throw new ValidationException(INVALID,
                    "A client secret recorded as expiring has to say when: providerConfig.oidc.secretExpiresAt is "
                            + "missing. State the date the provider shows for the secret, or record the secret as "
                            + "never expiring instead.");
        }
        if (expiry != SecretExpiry.DATED && expiresAt != null) {
            throw new ValidationException(INVALID,
                    "providerConfig.oidc.secretExpiresAt is accepted only alongside a secretExpiry of DATED. A secret "
                            + "that never expires, and one whose expiry nobody has stated, both carry no date.");
        }
        return expiry;
    }
}
