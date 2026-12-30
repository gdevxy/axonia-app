package dev.axonia.broker.domain;

import java.util.List;

import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.identity.api.IdpProvider;
import lombok.experimental.UtilityClass;

@UtilityClass
public class SsoConnectionRecordMother {

    public static SsoConnectionRecord.SsoConnectionRecordBuilder any() {

        return SsoConnectionRecord.builder().organizationId("acme").protocol(SsoProtocol.OIDC).displayName("Acme SSO")
                .status(SsoConnectionStatus.ENABLED).emailDomains(List.of("acme.example")).keycloakIdpAlias("acme-sso")
                .provider(IdpProvider.GENERIC_OIDC).health(SsoConnectionHealth.HEALTHY);
    }

    public static SsoConnectionRecord.SsoConnectionRecordBuilder entra() {

        return any().provider(IdpProvider.ENTRA).aadTenantId("11111111-2222-3333-4444-555555555555");
    }
}
