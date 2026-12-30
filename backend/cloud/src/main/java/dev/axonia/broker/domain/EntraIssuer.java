package dev.axonia.broker.domain;

/**
 * The OIDC issuer of a Microsoft directory, derived from the directory id rather than typed.
 *
 * <p>
 * An Entra connection's issuer carries no information the directory id does not already carry: Microsoft publishes
 * exactly one commercial-cloud sign-in address per tenant, and OpenID discovery for a tenant returns precisely the
 * string built here. Asking an administrator to type it therefore bought nothing and cost a field that could be got
 * wrong, in the one place where getting it wrong is expensive: {@code EntraTenantGuard} demands that the issuer and the
 * directory id name the same tenant, so a typo in either refused the whole write.
 *
 * <p>
 * Deriving it is not a way around that check. The derived string is put through {@code EntraTenantGuard} unchanged, and
 * the host pin there is what makes the {@code tid} on a later sign-in Microsoft's word rather than the administrator's
 * - see that class's javadoc. What changes is only who authors the string, not whether it is checked.
 */
public final class EntraIssuer {

    private static final String COMMERCIAL_CLOUD_ISSUER = "https://login.microsoftonline.com/%s/v2.0";

    private EntraIssuer() {
    }

    /**
     * The commercial-cloud issuer for {@code aadTenantId}. Only the commercial cloud, matching
     * {@link EntraTenantBinding}'s host set: the Graph and token base URLs in {@code EntraIdpConfig} are pinned there
     * too, so a sovereign-cloud issuer would be minted against the wrong cloud and could never work.
     */
    public static String of(String aadTenantId) {

        return COMMERCIAL_CLOUD_ISSUER.formatted(aadTenantId.strip());
    }
}
