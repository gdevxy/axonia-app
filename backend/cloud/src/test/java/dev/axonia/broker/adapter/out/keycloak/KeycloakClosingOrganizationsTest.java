package dev.axonia.broker.adapter.out.keycloak;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** {@link ManagedMemberCloseTest} drives the same against a real Keycloak. */
class KeycloakClosingOrganizationsTest {

    private static final String BASE_URL = "http://kc";
    private static final String ADMIN = BASE_URL + "/admin/realms/axonia";
    private static final String MEMBERS = ADMIN + "/organizations/kc-1/members?membershipType=MANAGED";
    private static final KeycloakGroupsProperties PROPS = new KeycloakGroupsProperties(BASE_URL, "axonia", "svc",
            "secret");

    private MockRestServiceServer server;
    private KeycloakClosingOrganizations sut;

    @BeforeEach
    void aKeycloakThatSignsTheServiceAccountIn() {

        var builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        sut = new KeycloakClosingOrganizations(KeycloakAdminClients.on(builder, PROPS), PROPS);
        server.expect(requestTo(BASE_URL + "/realms/axonia/protocol/openid-connect/token")).andRespond(withSuccess(
                "{\"access_token\":\"tok\",\"token_type\":\"Bearer\",\"expires_in\":300}", MediaType.APPLICATION_JSON));
    }

    @Test
    void everyPageOfMembersIsRead() {

        // given
        found();
        answers(MEMBERS + "&first=0&max=100", members(0, 100, "MANAGED"));
        answers(MEMBERS + "&first=100&max=100", members(100, 1, "MANAGED"));

        // when
        var members = sut.managedMembersOf("northwind");

        // then
        assertThat(members).hasSize(101).contains("member-0", "member-100");
        server.verify();
    }

    @Test
    void anUnmanagedMemberIsLeftOut() {

        // given
        found();
        answers(MEMBERS + "&first=0&max=100", members(0, 1, "UNMANAGED"));

        // when / then
        assertThat(sut.managedMembersOf("northwind")).isEmpty();
    }

    @Test
    void anUnknownOrganizationHoldsNothing() {

        // given
        answers(ADMIN + "/organizations?q=alias:northwind", "[]");
        answers(ADMIN + "/organizations?q=alias:northwind", "[]");

        // when
        sut.removeConnections("northwind");

        // then
        assertThat(sut.managedMembersOf("northwind")).isEmpty();
        server.verify();
    }

    @Test
    void membersThatCannotBeReadAreNotGuessedAbout() {

        // given
        found();
        server.expect(requestTo(MEMBERS + "&first=0&max=100")).andRespond(withServerError());

        // when / then
        assertThatThrownBy(() -> sut.managedMembersOf("northwind")).isInstanceOf(HttpServerErrorException.class);
    }

    @Test
    void onlyAConnectionOfThisOrganizationAloneIsRemoved() {

        // given
        found();
        answers(ADMIN + "/organizations/kc-1/identity-providers", """
                [{"alias":"own","config":{"axonia.connection":"own"},"organizationLinks":[{"organizationId":"kc-1"}]},
                 {"alias":"shared","config":{"axonia.connection":"shared"},
                  "organizationLinks":[{"organizationId":"kc-1"},{"organizationId":"kc-2"}]},
                 {"alias":"google","config":{},"organizationLinks":[{"organizationId":"kc-1"}]},
                 {"alias":"bare"}]
                """);
        server.expect(requestTo(ADMIN + "/identity-provider/instances/own")).andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());

        // when
        sut.removeConnections("northwind");

        // then
        server.verify();
    }

    private void found() {
        answers(ADMIN + "/organizations?q=alias:northwind", "[{\"id\":\"kc-1\",\"alias\":\"northwind\"}]");
    }

    private void answers(String url, String json) {
        server.expect(requestTo(url)).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private static String members(int from, int count, String type) {
        return IntStream.range(from, from + count)
                .mapToObj(number -> "{\"id\":\"member-%d\",\"membershipType\":\"%s\"}".formatted(number, type))
                .collect(Collectors.joining(",", "[", "]"));
    }
}
