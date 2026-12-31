package dev.axonia.broker.adapter.out.keycloak;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.SharedKeycloak;
import dev.axonia.broker.application.ConnectionRouting;
import dev.axonia.broker.application.WaysIn;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.identity.api.MemberActivation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Whose an account is, read from a real Keycloak as the narrowed service account. The accounts are arranged as the
 * realm's administrator.
 */
@Tag("integration")
class KeycloakAccountOwnershipTest {

    private static final String USERS = "/admin/realms/axonia-dev/users";
    private static final String COMPANY_LOGIN = "customer-acme";

    private static final KeycloakGroupsProperties PROPS = new KeycloakGroupsProperties(SharedKeycloak.baseUrl(),
            "axonia-dev", "axonia-svc", "s3cr3t");
    private static final RestClient SERVICE_ACCOUNT = KeycloakAdminClients
            .on(RestClient.builder().baseUrl(SharedKeycloak.baseUrl()), PROPS);

    private final List<String> created = new ArrayList<>();

    private final WaysIn sut = new WaysIn(new KeycloakFederatedIdentities(SERVICE_ACCOUNT, PROPS),
            new KeycloakPasswordCredentials(SERVICE_ACCOUNT, PROPS), mock(SsoConnectionStore.class),
            mock(ConnectionRouting.class), mock(MemberActivation.class));

    @AfterEach
    void leaveTheSharedRealmAsItWasFound() {

        created.forEach(subject -> admin().delete().uri(USERS + "/" + subject).retrieve().toBodilessEntity());
    }

    @Test
    void googleOwns() {

        assertThat(sut.ownedByPerson(accountLinkedOn("google"))).isTrue();
    }

    @Test
    void gitHubOwns() {

        assertThat(sut.ownedByPerson(accountLinkedOn("github"))).isTrue();
    }

    @Test
    void aPasswordOwns() {

        var subject = account(
                Map.of("credentials", List.of(Map.of("type", "password", "value", "a-password", "temporary", false))));

        assertThat(sut.ownedByPerson(subject)).isTrue();
    }

    @Test
    void aCompanyLoginAloneDoesNot() {

        assertThat(sut.ownedByPerson(accountLinkedOn(COMPANY_LOGIN))).isFalse();
    }

    @Test
    void googleLinkedBesideACompanyLoginStillOwns() {

        assertThat(sut.ownedByPerson(accountLinkedOn(COMPANY_LOGIN, "google"))).isTrue();
    }

    @Test
    void anAdministratorAwaitingTheirPasswordDoesNotOwnYet() {

        // given
        var subject = account(Map.of("requiredActions", List.of("UPDATE_PASSWORD")));
        assertThat(sut.ownedByPerson(subject)).isFalse();

        // when
        admin().put().uri(USERS + "/" + subject + "/reset-password").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("type", "password", "value", "a-password", "temporary", false)).retrieve()
                .toBodilessEntity();

        // then
        assertThat(sut.ownedByPerson(subject)).isTrue();
    }

    @Test
    void aTemporaryPasswordDoesNotOwnYet() {

        var subject = account(
                Map.of("credentials", List.of(Map.of("type", "password", "value", "a-password", "temporary", true))));

        assertThat(sut.ownedByPerson(subject)).isFalse();
    }

    @Test
    void anAccountThatCannotBeReadIsNotGuessedAbout() {

        assertThatThrownBy(() -> sut.ownedByPerson(UUID.randomUUID().toString()))
                .isInstanceOf(RestClientException.class);
    }

    private String accountLinkedOn(String... aliases) {

        var subject = account(Map.of());
        for (var alias : aliases) {
            admin().post().uri(USERS + "/" + subject + "/federated-identity/" + alias)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("identityProvider", alias, "userId", "upstream-" + subject, "userName", subject))
                    .retrieve().toBodilessEntity();
        }
        return subject;
    }

    private String account(Map<String, Object> ways) {

        var address = "ownership-" + UUID.randomUUID() + "@northwind.example";
        var user = new HashMap<>(ways);
        user.putAll(Map.of("username", address, "email", address, "enabled", true));
        var location = admin().post().uri(USERS).contentType(MediaType.APPLICATION_JSON).body(user).retrieve()
                .toBodilessEntity().getHeaders().getLocation();
        assertThat(location).isNotNull();
        var subject = location.getPath().substring(location.getPath().lastIndexOf('/') + 1);
        created.add(subject);
        return subject;
    }

    private static RestClient admin() {

        return RestClient.builder().baseUrl(SharedKeycloak.baseUrl())
                .defaultHeaders(headers -> headers.setBearerAuth(SharedKeycloak.adminToken())).build();
    }
}
