package dev.axonia.broker.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Extracts the customer tenant identifier out of an Entra login target URL.
 *
 * <p>
 * axonia's Azure app registration is multi-tenant and every customer grants it admin consent, so the Graph client
 * credential identifies axonia rather than a customer. That makes {@code sso_connection.aad_tenant_id} a capability on
 * its own: whichever tenant it names is the tenant every Microsoft Graph call is minted against.
 *
 * <p>
 * The login target that constrains it comes from the caller's own request body - the OIDC issuer, or an entity id and
 * single sign-on URL parsed out of unsigned, client-pasted SAML metadata. Nothing downstream re-derives it: Keycloak
 * brokers logins against whatever issuer the administrator configured, and it never sees {@code aadTenantId} at all.
 * The login target is therefore an attacker-controlled string, and the binding is worth something only because the
 * <em>host</em> is checked first. An exact, case-insensitive match against the Microsoft identity endpoints is what
 * makes the first path segment mean "a tenant Microsoft will actually authenticate against" rather than "whatever the
 * caller typed after a slash they also chose".
 *
 * <p>
 * On an accepted host the tenant is always the first path segment. That holds for every shape Entra emits:
 * {@code https://login.microsoftonline.com/{tenant}/v2.0}, the same without the {@code /v2.0} suffix, either with or
 * without a trailing slash, and the {@code https://sts.windows.net/{tenant}/} form used by SAML entity ids.
 *
 * <p>
 * Only the commercial cloud hosts are accepted. The sovereign clouds ({@code login.microsoftonline.us},
 * {@code login.partner.microsoftonline.cn}, {@code login.microsoftonline.de}) are rejected deliberately: the Graph and
 * token base URLs in {@code EntraIdpConfig} are pinned to the commercial cloud, so a sovereign issuer accepted here
 * would still have its Graph calls minted against the wrong cloud and could never work. Rejecting is the honest answer
 * until those base URLs become per-connection.
 *
 * <p>
 * A rejected host, a malformed URL, a URL with no path segment, and the multi-tenant placeholders {@code common},
 * {@code organizations} and {@code consumers} all yield an empty result, which callers must treat as "unbindable" and
 * reject. The placeholders are excluded explicitly rather than left to fail a comparison, because an administrator can
 * put the literal string into {@code aadTenantId} and satisfy the equality check with it.
 */
public final class EntraTenantBinding {

    private static final Set<String> MICROSOFT_LOGIN_HOSTS = Set.of("login.microsoftonline.com", "sts.windows.net");

    private static final Set<String> MULTI_TENANT_PLACEHOLDERS = Set.of("common", "organizations", "consumers");

    private EntraTenantBinding() {
    }

    public static Optional<String> tenantOf(String loginTargetUrl) {

        if (loginTargetUrl == null || loginTargetUrl.isBlank()) {
            return Optional.empty();
        }
        return parse(loginTargetUrl.strip()).filter(EntraTenantBinding::isMicrosoftLoginHost)
                .flatMap(EntraTenantBinding::firstPathSegment).filter(EntraTenantBinding::namesOneCustomerTenant);
    }

    public static boolean binds(String aadTenantId, String loginTargetUrl) {

        return tenantOf(loginTargetUrl).filter(t -> t.equalsIgnoreCase(aadTenantId.strip())).isPresent();
    }

    private static Optional<URI> parse(String url) {

        try {
            return Optional.of(new URI(url));
        } catch (URISyntaxException ex) {
            return Optional.empty();
        }
    }

    /**
     * Shared with {@code MicrosoftAppDiscovery} so that "this is a Microsoft login host" is decided once, and a
     * sovereign cloud this class rejects can never be handed a Microsoft-only discovery parameter.
     */
    public static boolean isMicrosoftLoginHost(URI uri) {

        var host = uri.getHost();
        return host != null && MICROSOFT_LOGIN_HOSTS.contains(host.toLowerCase(Locale.ROOT));
    }

    private static Optional<String> firstPathSegment(URI uri) {

        var path = uri.getPath();
        if (path == null || path.length() < 2) {
            return Optional.empty();
        }
        var segment = path.substring(1).split("/", 2)[0];
        return segment.isBlank() ? Optional.empty() : Optional.of(segment);
    }

    private static boolean namesOneCustomerTenant(String segment) {

        return !MULTI_TENANT_PLACEHOLDERS.contains(segment.toLowerCase(Locale.ROOT));
    }
}
