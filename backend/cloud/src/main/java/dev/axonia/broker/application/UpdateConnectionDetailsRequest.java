package dev.axonia.broker.application;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request body for {@code PUT /sso/connections/{id}/details}.
 *
 * <p>
 * Exactly the two fields of a connection that are the customer's own words rather than anything axonia checked: what
 * the connection is called, and which email domains it claims. Neither is evidence about the provider, so neither may
 * travel with a credential and neither moves a tick.
 *
 * <p>
 * There is deliberately no {@code providerConfig} here, and that absence is the whole reason this request exists
 * separately from {@link UpdateSsoConnectionRequest}. That one replaces the connection and demands the credential
 * again, because it rewrites the identity provider; the stored secret is never returned to a console, so an
 * administrator who wants to fix a typed name or declare a proved domain has no way to satisfy it. Making
 * {@code providerConfig} optional there instead would have left a route that silently keeps a credential its caller did
 * not send, which is the shape that later keeps a stale one nobody meant to keep.
 *
 * <p>
 * {@code emailDomains} carries the same ceiling as {@link CreateSsoConnectionRequest}, because it is the same field.
 */
public record UpdateConnectionDetailsRequest(@NotBlank @Size(max = 100) String displayName,
        @NotNull @Size(max = 20) List<@NotBlank @Size(max = 253) String> emailDomains) {

    public UpdateConnectionDetailsRequest {
        emailDomains = emailDomains != null ? List.copyOf(emailDomains) : null;
    }
}
