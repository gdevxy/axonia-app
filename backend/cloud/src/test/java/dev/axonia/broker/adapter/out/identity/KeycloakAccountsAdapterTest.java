package dev.axonia.broker.adapter.out.identity;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Unit test for {@link KeycloakAccountsAdapter}, on the harness {@code KeycloakHubOrganizationsAdapterTest} uses: every
 * call the adapter makes is an expectation, so an unexpected one fails the mock.
 */
class KeycloakAccountsAdapterTest {

    private static final String BASE_URL = "http://kc";
    private static final String REALM = "axonia";
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String USER_DELETE_URL = BASE_URL + "/admin/realms/" + REALM + "/users/sub-123";
    private static final String TOKEN_JSON = "{\"access_token\":\"tok\",\"token_type\":\"Bearer\",\"expires_in\":300}";

    private static KeycloakGroupsProperties props() {
        return new KeycloakGroupsProperties(BASE_URL, REALM, "svc", "secret");
    }

    private static KeycloakAccountsAdapter adapterOn(RestClient.Builder builder) {
        return new KeycloakAccountsAdapter(KeycloakAdminClients.on(builder, props()), props());
    }

    @Test
    void deleteAccount_issuesDelete() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(USER_DELETE_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // when / then
        assertDoesNotThrow(() -> adapter.deleteAccount("sub-123"));
        server.verify();
    }

    @Test
    void deleteAccount_toleratesAlreadyAbsent() {

        // given - a re-run after a prior partial failure, where this step already succeeded
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(USER_DELETE_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // when / then
        assertDoesNotThrow(() -> adapter.deleteAccount("sub-123"));
        server.verify();
    }

    @Test
    void deleteAccount_surfacesUnexpectedFailure() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(USER_DELETE_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        // when / then
        assertThrows(RestClientException.class, () -> adapter.deleteAccount("sub-123"));
        server.verify();
    }
}
