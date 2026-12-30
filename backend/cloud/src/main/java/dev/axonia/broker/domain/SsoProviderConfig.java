package dev.axonia.broker.domain;

import java.time.Instant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Protocol-specific provider config carried on SSO connection create/update requests.
 *
 * <p>
 * Exactly one of {@code oidc} or the SAML fields should be non-null, matching the {@link SsoProtocol} declared on the
 * enclosing request. The service layer enforces the match and rejects requests where the config does not align with the
 * protocol.
 *
 * <p>
 * A SAML connection says where its metadata is in one of two ways, and either is enough. {@code samlMetadataXml} is the
 * document itself, pasted once and frozen at that moment. {@code samlMetadataUrl} is where the provider publishes it,
 * which Keycloak re-reads on its own schedule, so a certificate the customer rolls keeps working with nobody touching
 * axonia. {@code SsoProviderConfigMapper} refuses a SAML config carrying neither.
 *
 * @param samlMetadataUrl
 *            where the provider publishes its federation metadata. Accepted only from a generic SAML connection, and
 *            shape-checked before it is stored, because Keycloak dereferences it from inside the private network. An
 *            Entra connection derives it instead and is refused if it sends one.
 * @param samlApplicationId
 *            the Entra application registration this connection federates, which is the other half of the derived
 *            metadata URL. Meaningful only where the URL is derived; every other path ignores it.
 */
public record SsoProviderConfig(@Valid OidcConfig oidc, @Size(max = 1_000_000) String samlMetadataXml,
        @Size(max = 2048) String samlMetadataUrl, @Size(max = 64) String samlApplicationId) {

    /**
     * A config that names no descriptor URL, which is every OIDC connection and every SAML one resting on a paste.
     *
     * <p>
     * Kept because the descriptor URL is one connection shape among several rather than a new requirement on all of
     * them, and because the canonical constructor stays the only creator Jackson binds a request body through - a
     * secondary constructor is never a creator for a record unless it says so.
     */
    public SsoProviderConfig(OidcConfig oidc, String samlMetadataXml) {
        this(oidc, samlMetadataXml, null, null);
    }

    /**
     * OIDC-specific fields. {@code clientSecret} is never persisted; it is passed straight to Keycloak.
     *
     * <p>
     * {@code issuer} carries no {@code @NotBlank}, and that is not a weakened rule: it is a rule that moved somewhere
     * it can be stated correctly. A vendor federating a Microsoft directory has its issuer derived from
     * {@code aadTenantId} and must not send one at all, while every other vendor must. Which of the two applies depends
     * on {@code provider}, a field of the enclosing request that a constraint on this record cannot see, so
     * {@code OidcIssuerSource} owns both halves of it.
     *
     * <p>
     * {@code secretExpiry} and {@code secretExpiresAt} say what happens to the secret being sent, and they are checked
     * against each other in {@code OidcCredentialSource} rather than by a constraint here, for the reason
     * {@code issuer} gives one paragraph up: the rule is about the pair rather than about either field, and a
     * {@code @NotNull} on one of them could only ever state half of it. A body that states neither is accepted and
     * records {@link SecretExpiry#UNKNOWN}, because saying nothing is a true answer that the console form, not this
     * record, is the right place to stop an administrator giving.
     *
     * @param secretExpiry
     *            what the caller says becomes of this secret. Absent means nothing was stated, which is recorded as
     *            {@link SecretExpiry#UNKNOWN} rather than inherited from whatever the row said about the secret this
     *            write is replacing.
     * @param secretExpiresAt
     *            when it stops working, carried only alongside {@link SecretExpiry#DATED}.
     */
    public record OidcConfig(@Size(max = 2048) String issuer, @NotBlank @Size(max = 512) String clientId,
            @NotBlank @Size(max = 2048) String clientSecret, @Size(max = 512) String scopes, SecretExpiry secretExpiry,
            Instant secretExpiresAt) {

        /**
         * A config stating nothing about the secret's lifetime, which is every body written before that choice existed
         * and every path that has no lifetime to state.
         *
         * <p>
         * Kept for the reason the enclosing record keeps its own short form: the canonical constructor stays the only
         * creator Jackson binds a request body through, so a secondary one adds a call shape without adding a wire
         * shape.
         *
         * <p>
         * <strong>It defaults both expiry fields to null silently, and null is recorded as
         * {@link SecretExpiry#UNKNOWN}.</strong> That is right for a caller with no lifetime to state and wrong for one
         * rewriting a config that already carries one: a rewrite reaching for this four-argument shape would reset
         * every write's stated lifetime, and no test would fail, because every existing call site is a test that never
         * states one. Exactly one rewrite exists in production code today, {@code OidcIssuerSource.withIssuer}, which
         * carries both fields across by hand and is pinned by
         * {@code SsoConnectionServiceTest.create_entra_keepsTheStatedExpiryAcrossTheDerivedIssuer}. A second one must
         * do the same, or use the canonical constructor.
         */
        public OidcConfig(String issuer, String clientId, String clientSecret, String scopes) {
            this(issuer, clientId, clientSecret, scopes, null, null);
        }
    }
}
