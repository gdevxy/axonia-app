package dev.axonia.broker.adapter.out.keycloak;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakIdentityProvidersTest {

    private static final String BASE_URL = "http://kc";
    private static final String IDP_URL = BASE_URL + "/admin/realms/axonia/identity-provider/instances/acme";

    private final RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final RestClient client = builder.build();

    @Test
    void aStoredProviderIsItsRepresentation() {

        // given
        server.expect(requestTo(IDP_URL)).andRespond(withSuccess("{\"alias\":\"acme\"}", MediaType.APPLICATION_JSON));

        // when
        var found = KeycloakIdentityProviders.find(client, "axonia", "acme");

        // then
        server.verify();
        assertThat(found).hasValueSatisfying(provider -> assertThat(provider).containsEntry("alias", "acme"));
    }

    @Test
    void aProviderKeycloakDoesNotHoldIsAbsent() {

        // given
        server.expect(requestTo(IDP_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        // when
        var found = KeycloakIdentityProviders.find(client, "axonia", "acme");

        // then
        server.verify();
        assertThat(found).isEmpty();
    }

    @Test
    void aRefusedReadIsThrownWithEverythingKeycloakAnswered() {

        // given
        server.expect(requestTo(IDP_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"HTTP 401 Unauthorized\"}"));

        // when
        var refused = catchThrowableOfType(HttpClientErrorException.Unauthorized.class,
                () -> KeycloakIdentityProviders.find(client, "axonia", "acme"));

        // then
        server.verify();
        assertThat(refused.getStatusText()).isEqualTo("Unauthorized");
        assertThat(refused.getResponseHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
        assertThat(refused.getResponseBodyAsString()).isEqualTo("{\"error\":\"HTTP 401 Unauthorized\"}");
    }

    @Test
    void aKeycloakThatFailsToAnswerIsThrownAsAServerError() {

        // given
        server.expect(requestTo(IDP_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        // when
        var failed = catchThrowableOfType(HttpServerErrorException.ServiceUnavailable.class,
                () -> KeycloakIdentityProviders.find(client, "axonia", "acme"));

        // then
        server.verify();
        assertThat(failed.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
