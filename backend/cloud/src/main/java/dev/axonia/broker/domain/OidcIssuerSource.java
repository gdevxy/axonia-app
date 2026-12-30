package dev.axonia.broker.domain;

import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.error.ValidationException;

/**
 * Who decides where an OIDC connection sends people to sign in: the vendor, or the caller.
 *
 * <p>
 * A vendor that federates a Microsoft directory has exactly one sign-in address per directory, so axonia builds it from
 * {@code aadTenantId} ({@link EntraIssuer}) and refuses to accept one from the request. Every other vendor still has to
 * say where its provider lives, which is why the requirement moved here rather than being dropped: it used to be a
 * {@code @NotBlank} on {@link SsoProviderConfig.OidcConfig#issuer()}, which cannot ask what the provider is, and
 * weakening it to "optional" would have let a generic OIDC connection be saved with no address at all. Both halves of
 * that one question live here so neither can be answered without the other.
 *
 * <p>
 * A supplied issuer is <strong>rejected</strong> rather than overwritten, mirroring
 * {@code EntraTenantGuard#validatedTenantForCreate}'s refusal of an {@code aadTenantId} on a non-Entra body and for the
 * same reason: silently replacing a value the caller sent would let an administrator believe they had pointed the
 * connection somewhere they had not.
 *
 * <p>
 * {@link #resolvedInto} must run before {@code SsoProviderConfigMapper#toBrokerConfig},
 * {@code SsoProviderConfigMapper#addressOf} and {@code EntraTenantGuard}, because all three read the issuer back out of
 * the config and would otherwise see a blank one - the guard most of all, since it checks the derived string against
 * the directory id and would refuse every Entra write.
 */
public final class OidcIssuerSource {

    private OidcIssuerSource() {
    }

    /** The config the three consumers above are handed, with the issuer settled by the provider. */
    public static SsoProviderConfig resolvedInto(IdpProvider provider, SsoProtocol protocol, String aadTenantId,
            SsoProviderConfig config) {

        if (protocol != SsoProtocol.OIDC || config.oidc() == null) {
            return config;
        }
        var issuer = config.oidc().issuer();
        if (!provider.federatesMicrosoftDirectory()) {
            requireIssuerSupplied(provider, issuer);
            return config;
        }
        refuseSuppliedIssuer(provider, issuer);
        requireDirectoryToDeriveFrom(aadTenantId);
        return new SsoProviderConfig(withIssuer(config.oidc(), EntraIssuer.of(aadTenantId)), config.samlMetadataXml(),
                config.samlMetadataUrl(), config.samlApplicationId());
    }

    private static void requireIssuerSupplied(IdpProvider provider, String issuer) {

        if (issuer == null || issuer.isBlank()) {
            throw new ValidationException("SSO_ISSUER_INVALID", "An issuer is required for provider " + provider
                    + " - it is the address the customer's users are sent to sign in at. Only a provider federating a "
                    + "Microsoft directory has one derived for it, from aadTenantId.");
        }
    }

    private static void refuseSuppliedIssuer(IdpProvider provider, String issuer) {

        if (issuer != null && !issuer.isBlank()) {
            throw new ValidationException("SSO_CONFIG_MISMATCH",
                    "providerConfig.oidc.issuer is not accepted on a " + provider
                            + " connection: it is derived from aadTenantId, because Microsoft publishes exactly one "
                            + "sign-in address per directory. Omit it.");
        }
    }

    /**
     * A blank directory id is refused here rather than left to {@code EntraTenantGuard}, which says the same thing one
     * step later. There is nothing to derive from, so the config would reach {@code toBrokerConfig} carrying no issuer
     * and be refused for the wrong reason: a missing address, when what is actually missing is the directory it would
     * have been built from.
     */
    private static void requireDirectoryToDeriveFrom(String aadTenantId) {

        if (aadTenantId == null || aadTenantId.isBlank()) {
            throw new ValidationException("SSO_CONFIG_MISMATCH",
                    "An Entra connection requires a non-blank aadTenantId - the sign-in address is derived from it, "
                            + "and it identifies the customer tenant that Microsoft Graph calls target");
        }
    }

    /**
     * Every other field is carried across untouched, the two credential ones included. This rewrite exists to settle
     * the issuer and must not quietly drop what the body said about the secret's lifetime on its way past, which is
     * what {@code OidcCredentialSource} reads one step later.
     */
    private static SsoProviderConfig.OidcConfig withIssuer(SsoProviderConfig.OidcConfig oidc, String issuer) {

        return new SsoProviderConfig.OidcConfig(issuer, oidc.clientId(), oidc.clientSecret(), oidc.scopes(),
                oidc.secretExpiry(), oidc.secretExpiresAt());
    }
}
