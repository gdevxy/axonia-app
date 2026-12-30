package dev.axonia.broker.application;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.identity.api.IdpProvider;

/**
 * Request body for {@code POST /sso/connections}.
 *
 * <p>
 * The {@code providerConfig} carries protocol-specific fields: an {@link SsoProviderConfig.OidcConfig} for OIDC, or a
 * raw SAML metadata XML string for SAML. The service layer parses and routes accordingly.
 *
 * <p>
 * {@code provider} is the IdP vendor and {@code aadTenantId} is the customer's Entra tenant, required when the provider
 * is {@link IdpProvider#ENTRA} and ignored otherwise. Together they make this connection the Organization's IdP record,
 * so onboarding a customer needs no deployment config change.
 *
 * <p>
 * An {@link IdpProvider#ENTRA} body carries no {@code providerConfig.oidc.issuer}. Microsoft publishes exactly one
 * sign-in address per directory, so axonia derives it from {@code aadTenantId} and refuses a body that supplies one -
 * see {@code OidcIssuerSource}. Every other OIDC vendor must still supply it.
 *
 * <p>
 * {@code provider} is deliberately optional: clients that predate it omit it entirely, and an absent provider is
 * normalized to the generic entry matching the declared {@code protocol} - {@link IdpProvider#GENERIC_OIDC} or
 * {@link IdpProvider#GENERIC_SAML}. That is the only vendor such a body actually evidences, and it keeps every
 * vendor-specific path opt-in.
 */
public record CreateSsoConnectionRequest(@NotNull SsoProtocol protocol, @NotBlank @Size(max = 100) String displayName,
        @NotNull @Size(max = 20) List<@NotBlank @Size(max = 253) String> emailDomains, IdpProvider provider,
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$", message = "must be a Microsoft Entra tenant GUID") String aadTenantId,
        @NotNull @Valid SsoProviderConfig providerConfig) {

    public CreateSsoConnectionRequest {
        emailDomains = emailDomains != null ? List.copyOf(emailDomains) : null;
        provider = provider != null ? provider : genericFor(protocol);
    }

    private static IdpProvider genericFor(SsoProtocol protocol) {

        return protocol == SsoProtocol.SAML ? IdpProvider.GENERIC_SAML : IdpProvider.GENERIC_OIDC;
    }
}
