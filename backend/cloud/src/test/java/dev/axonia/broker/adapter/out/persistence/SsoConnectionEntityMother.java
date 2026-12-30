package dev.axonia.broker.adapter.out.persistence;

import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.domain.SsoConnectionHealth;
import dev.axonia.identity.api.IdpProvider;
import lombok.experimental.UtilityClass;

@UtilityClass
public class SsoConnectionEntityMother {

    public static SsoConnectionEntity.SsoConnectionEntityBuilder any() {

        return SsoConnectionEntity.builder().organizationId("acme").protocol("OIDC").displayName("Acme SSO")
                .status(SsoConnectionStatus.ENABLED.name()).emailDomains("acme.example").keycloakIdpAlias("acme-sso")
                .provider(IdpProvider.GENERIC_OIDC.name()).health(SsoConnectionHealth.HEALTHY.name());
    }

    public static SsoConnectionEntity.SsoConnectionEntityBuilder entra() {

        return any().provider(IdpProvider.ENTRA.name()).aadTenantId("11111111-2222-3333-4444-555555555555");
    }
}
