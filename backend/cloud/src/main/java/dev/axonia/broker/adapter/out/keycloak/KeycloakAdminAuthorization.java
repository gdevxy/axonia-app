package dev.axonia.broker.adapter.out.keycloak;

import java.time.Clock;
import java.time.Duration;
import java.util.function.UnaryOperator;

import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.shared.api.http.ClientCredentialsAuthorization;

/**
 * The Keycloak admin API's client-credentials token, carried by the one client that calls the API (ADR-0008). Every
 * call on that client is an admin call, so the registration is fixed: the {@code axonia-svc} service account, built
 * from {@link KeycloakGroupsProperties} rather than from {@code spring.security.oauth2.client.*} so no Boot
 * auto-configuration reads it as a login client.
 *
 * <p>
 * Keycloak's service-account tokens live five minutes, so one is renewed a minute before it expires. The registration
 * is built with the client, so a blank client id fails the boot rather than every admin call.
 */
public final class KeycloakAdminAuthorization {

    static final String REGISTRATION_ID = "axonia-svc";

    static final Duration RENEWAL_MARGIN = Duration.ofSeconds(60);

    private KeycloakAdminAuthorization() {
    }

    public static RestClient adminClient(RestClient.Builder configured, KeycloakGroupsProperties props, Clock clock) {
        return new ClientCredentialsAuthorization(new InMemoryClientRegistrationRepository(registration(props)),
                request -> REGISTRATION_ID, clock, RENEWAL_MARGIN).authorize(configured, UnaryOperator.identity());
    }

    static ClientRegistration registration(KeycloakGroupsProperties props) {
        return ClientRegistration.withRegistrationId(REGISTRATION_ID).clientId(props.clientId())
                .clientSecret(props.clientSecret())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri(UriComponentsBuilder.fromUriString(props.baseUrl())
                        .path("/realms/{realm}/protocol/openid-connect/token").buildAndExpand(props.realm())
                        .toUriString())
                .build();
    }
}
