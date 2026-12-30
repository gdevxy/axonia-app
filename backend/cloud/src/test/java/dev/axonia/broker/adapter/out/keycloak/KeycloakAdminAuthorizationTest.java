package dev.axonia.broker.adapter.out.keycloak;

import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.configuration.KeycloakGroupsProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakAdminAuthorizationTest {

    @Test
    void theRegistrationIsTheServiceAccountsClientCredentialsGrantAtItsRealmsTokenEndpoint() {

        // when
        var registration = KeycloakAdminAuthorization
                .registration(new KeycloakGroupsProperties("http://kc", "axonia", "axonia-svc", "s3cr3t"));

        // then
        assertThat(registration.getRegistrationId()).isEqualTo("axonia-svc");
        assertThat(registration.getClientId()).isEqualTo("axonia-svc");
        assertThat(registration.getClientSecret()).isEqualTo("s3cr3t");
        assertThat(registration.getClientAuthenticationMethod())
                .isEqualTo(ClientAuthenticationMethod.CLIENT_SECRET_POST);
        assertThat(registration.getAuthorizationGrantType()).isEqualTo(AuthorizationGrantType.CLIENT_CREDENTIALS);
        assertThat(registration.getScopes()).isEmpty();
        assertThat(registration.getProviderDetails().getTokenUri())
                .isEqualTo("http://kc/realms/axonia/protocol/openid-connect/token");
    }

    @Test
    void theTokenServerReceivesTheRealmsTokenPathAsWritten() {

        // given
        var builder = RestClient.builder().baseUrl("http://kc");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://kc/realms/axonia/protocol/openid-connect/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"tok-1\",\"token_type\":\"Bearer\",\"expires_in\":300}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://kc/admin/realms/axonia/users")).andRespond(withSuccess());
        var admin = KeycloakAdminAuthorization.adminClient(builder,
                new KeycloakGroupsProperties("http://kc", "axonia", "axonia-svc", "s3cr3t"), Clock.systemUTC());

        // when
        admin.get().uri("/admin/realms/axonia/users").retrieve().toBodilessEntity();

        // then - requestTo compares the URI as sent, so an encoding applied twice would fail here
        server.verify();
    }

    @Test
    void aBlankClientIdFailsWhenTheClientIsBuiltNotOnItsFirstCall() {

        var blank = new KeycloakGroupsProperties("http://kc", "axonia", " ", "s3cr3t");

        assertThatThrownBy(() -> KeycloakAdminAuthorization.adminClient(RestClient.builder(), blank, Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("clientId");
    }
}
