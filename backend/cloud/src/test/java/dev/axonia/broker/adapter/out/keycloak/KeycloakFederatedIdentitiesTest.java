package dev.axonia.broker.adapter.out.keycloak;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.application.port.out.MemberIdentityLinks.MemberLink;
import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * The two admin-API routes a connection succession's record and reversal rest on, driven against a
 * {@link MockRestServiceServer} rather than a live Keycloak. Every HTTP call the adapter makes is registered as an
 * expectation, so an unexpected one fails the mock.
 */
class KeycloakFederatedIdentitiesTest {

    private static final String BASE_URL = "http://kc";
    private static final String REALM = "axonia";
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String LINKS_URL = BASE_URL + "/admin/realms/" + REALM + "/users/sub-ada/federated-identity";
    private static final String TOKEN_JSON = "{\"access_token\":\"tok\",\"token_type\":\"Bearer\",\"expires_in\":300}";

    /**
     * The one fact a succession cannot learn any other way: the matching happens inside Keycloak and reports nothing
     * back, but it leaves a link behind on an alias of each of the two connections.
     */
    @Test
    void readsTheAliasesAMemberIsFederatedOn() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectServiceAccountToken(server);
        server.expect(requestTo(LINKS_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess("""
                [{"identityProvider":"acme-okta","userId":"u-1","userName":"ada@old.ch"},
                 {"identityProvider":"acme-entra","userId":"u-2","userName":"ada@new.ch"}]""",
                MediaType.APPLICATION_JSON));

        // then
        assertThat(adapter.federatedIdentitiesOf("sub-ada")).containsExactly("acme-okta", "acme-entra");
        server.verify();
    }

    @Test
    void readsTheNameKeptOnEachLink() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectServiceAccountToken(server);
        server.expect(requestTo(LINKS_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess("""
                [{"identityProvider":"acme-okta","userId":"u-1","userName":"ada@old.ch"},
                 {"identityProvider":"acme-entra","userId":"u-2"}]""", MediaType.APPLICATION_JSON));

        // then
        assertThat(adapter.linksOf("sub-ada")).containsExactly(new MemberLink("acme-okta", "ada@old.ch"),
                new MemberLink("acme-entra", null));
        server.verify();
    }

    /**
     * An account with no brokered link at all answers an empty array, and a link whose {@code identityProvider} is
     * missing names no alias - neither is a failure, and neither may become a null in the set the recorder compares
     * against.
     */
    @Test
    void readsNoAliasesFromAnAccountThatHasNone() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectServiceAccountToken(server);
        server.expect(requestTo(LINKS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[{\"userId\":\"u-1\"}]", MediaType.APPLICATION_JSON));

        // then
        assertThat(adapter.federatedIdentitiesOf("sub-ada")).isEmpty();
        server.verify();
    }

    @Test
    void anAnswerWithoutAListIsNoAnswer() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectServiceAccountToken(server);
        server.expect(requestTo(LINKS_URL)).andExpect(method(HttpMethod.GET)).andRespond(withStatus(HttpStatus.OK));

        // then
        assertThatThrownBy(() -> adapter.linksOf("sub-ada")).isInstanceOf(RestClientException.class);
        server.verify();
    }

    /** Undoing a match breaks the link and leaves the account alone, which is the whole reason it reverses at all. */
    @Test
    void unlinksOneAliasFromAMember() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectServiceAccountToken(server);
        server.expect(requestTo(LINKS_URL + "/acme-entra")).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // then
        assertDoesNotThrow(() -> adapter.unlink("sub-ada", "acme-entra"));
        server.verify();
    }

    /** An alias the member is not linked on is already in the state the caller asked for. */
    @Test
    void unlinkingAnAliasTheMemberDoesNotHoldIsNotAFailure() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectServiceAccountToken(server);
        server.expect(requestTo(LINKS_URL + "/acme-entra")).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // then
        assertDoesNotThrow(() -> adapter.unlink("sub-ada", "acme-entra"));
        server.verify();
    }

    /** Anything else is a broker failure the caller has to see, not a link quietly left standing. */
    @Test
    void unlinkRaisesWhenTheBrokerRefuses() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectServiceAccountToken(server);
        server.expect(requestTo(LINKS_URL + "/acme-entra")).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        // then
        assertThatThrownBy(() -> adapter.unlink("sub-ada", "acme-entra")).isInstanceOf(RestClientException.class);
        server.verify();
    }

    private static void expectServiceAccountToken(MockRestServiceServer server) {

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    }

    private static KeycloakFederatedIdentities adapterOn(RestClient.Builder builder) {

        var props = new KeycloakGroupsProperties(BASE_URL, REALM, "svc", "secret");
        return new KeycloakFederatedIdentities(KeycloakAdminClients.on(builder, props), props);
    }
}
