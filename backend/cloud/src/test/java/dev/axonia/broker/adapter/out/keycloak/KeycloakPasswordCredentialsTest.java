package dev.axonia.broker.adapter.out.keycloak;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.configuration.KeycloakGroupsProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withForbiddenRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakPasswordCredentialsTest {

    private MockRestServiceServer server;
    private KeycloakPasswordCredentials sut;

    @BeforeEach
    void bindToAMockKeycloak() {

        var builder = RestClient.builder().baseUrl("http://kc");
        server = MockRestServiceServer.bindTo(builder).build();
        sut = new KeycloakPasswordCredentials(builder.build(),
                new KeycloakGroupsProperties("http://kc", "axonia", "svc", "secret"));
    }

    @Test
    void aPasswordAmongOtherCredentialsCounts() {

        givenAnswer(json("[{\"id\":\"1\",\"type\":\"otp\"},{\"id\":\"2\",\"type\":\"password\"}]"));
        givenUser(json("{\"id\":\"sub-ada\",\"requiredActions\":[]}"));

        assertThat(sut.hasPassword("sub-ada")).isTrue();
    }

    @Test
    void aPasswordStillToBeReplacedDoesNotCount() {

        givenAnswer(json("[{\"id\":\"2\",\"type\":\"password\"}]"));
        givenUser(json("{\"id\":\"sub-ada\",\"requiredActions\":[\"UPDATE_PASSWORD\"]}"));

        assertThat(sut.hasPassword("sub-ada")).isFalse();
    }

    @Test
    void aFailedReadOfThePendingActionsIsNotAnAnswer() {

        givenAnswer(json("[{\"id\":\"2\",\"type\":\"password\"}]"));
        givenUser(withServerError());

        assertThatThrownBy(() -> sut.hasPassword("sub-ada")).isInstanceOf(RestClientException.class);
    }

    @Test
    void anotherCredentialAloneDoesNot() {

        givenAnswer(json("[{\"id\":\"1\",\"type\":\"otp\"}]"));

        assertThat(sut.hasPassword("sub-ada")).isFalse();
    }

    @Test
    void aRefusedReadIsNotAMissingPassword() {

        givenAnswer(withForbiddenRequest());

        assertThatThrownBy(() -> sut.hasPassword("sub-ada")).isInstanceOf(RestClientException.class);
    }

    @Test
    void aFailedReadIsNotAMissingPassword() {

        givenAnswer(withServerError());

        assertThatThrownBy(() -> sut.hasPassword("sub-ada")).isInstanceOf(RestClientException.class);
    }

    private void givenAnswer(ResponseCreator answer) {

        server.expect(requestTo("http://kc/admin/realms/axonia/users/sub-ada/credentials"))
                .andExpect(method(HttpMethod.GET)).andRespond(answer);
    }

    private void givenUser(ResponseCreator answer) {

        server.expect(requestTo("http://kc/admin/realms/axonia/users/sub-ada")).andExpect(method(HttpMethod.GET))
                .andRespond(answer);
    }

    private static ResponseCreator json(String body) {

        return withSuccess(body, MediaType.APPLICATION_JSON);
    }
}
