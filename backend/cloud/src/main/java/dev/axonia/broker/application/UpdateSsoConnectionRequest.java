package dev.axonia.broker.application;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.identity.api.IdpProvider;

/**
 * Request body for {@code PUT /sso/connections/{id}}.
 *
 * <p>
 * Protocol cannot change on update - only displayName, emailDomains, the IdP vendor pairing
 * ({@code provider}/{@code aadTenantId}) and the provider config (e.g. rotated OIDC secret or refreshed SAML metadata)
 * may be updated.
 *
 * <p>
 * {@code provider} and {@code aadTenantId} are optional and absent means "leave unchanged", never "clear". Clients that
 * predate them omit them entirely, and update is the only way to repair a connection whose stored pairing is
 * incomplete: a row backfilled to {@code ENTRA} with no tenant silently no-ops group discovery and avatar sync, and
 * before these fields existed the only remedy was deleting the connection, which tears down the live Keycloak IdP.
 *
 * <p>
 * An {@code ENTRA} row's {@code providerConfig.oidc.issuer} is derived from the effective {@code aadTenantId} - the one
 * this body carries, or the stored one when it carries none - and a body supplying an issuer is refused. That makes the
 * repair above cost the directory id on an OIDC row: without it there is no address to derive, and the write is refused
 * rather than allowed to record a sign-in target nothing pinned to Microsoft. See {@code OidcIssuerSource}.
 */
public record UpdateSsoConnectionRequest(@NotBlank @Size(max = 100) String displayName,
        @NotNull @Size(max = 20) List<@NotBlank @Size(max = 253) String> emailDomains, IdpProvider provider,
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$", message = "must be a Microsoft Entra tenant GUID") String aadTenantId,
        @NotNull @Valid SsoProviderConfig providerConfig) {

    public UpdateSsoConnectionRequest {
        emailDomains = emailDomains != null ? List.copyOf(emailDomains) : null;
    }
}
