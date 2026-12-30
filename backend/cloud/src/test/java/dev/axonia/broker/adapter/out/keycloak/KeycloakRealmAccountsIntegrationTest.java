package dev.axonia.broker.adapter.out.keycloak;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import dev.axonia.SharedKeycloak;
import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link KeycloakRealmAccounts} against the real realm, as the real service account: {@code axonia-svc}'s narrowed
 * grant must be enough to list users, and the representation Keycloak actually returns must carry what the backfill
 * reads. A stubbed Admin API would only repeat the assumptions this class exists to check. Read-only, so it leaves the
 * shared realm as it found it.
 */
@Tag("integration")
class KeycloakRealmAccountsIntegrationTest {

    private static final String REALM = "axonia-dev";

    private static final KeycloakGroupsProperties PROPS = new KeycloakGroupsProperties(SharedKeycloak.baseUrl(), REALM,
            "axonia-svc", "s3cr3t");

    private final KeycloakRealmAccounts sut = new KeycloakRealmAccounts(
            KeycloakAdminClients.on(RestClient.builder().baseUrl(SharedKeycloak.baseUrl()), PROPS), PROPS);

    @Test
    void listsEveryUserOfTheRealmWithTheFieldsTheBackfillReads() throws Exception {

        // when
        var accounts = sut.all();

        // then
        assertThat(accounts).hasSize(realmUserCount());
        assertThat(accounts).filteredOn(account -> "alice".equals(account.username())).singleElement()
                .satisfies(alice -> {
                    assertThat(alice.subject()).isNotBlank();
                    assertThat(alice.email()).isNotBlank();
                    // the realm gives alice no name parts, so the username stands in
                    assertThat(alice.displayName()).isEqualTo("alice");
                    assertThat(alice.createdAt()).isNotNull();
                    assertThat(alice.enabled()).isTrue();
                });
        // Measured, not assumed: the realm holds service-account-axonia-svc, and the listing already leaves it out.
        // RealmAccountImport still skips the prefix, so a Keycloak that starts listing them changes nothing.
        assertThat(accounts).noneMatch(account -> account.username().startsWith("service-account-"));
    }

    private static int realmUserCount() throws Exception {

        try (var http = HttpClient.newHttpClient()) {
            var response = http.send(
                    HttpRequest
                            .newBuilder(
                                    URI.create(SharedKeycloak.baseUrl() + "/admin/realms/" + REALM + "/users/count"))
                            .header("Authorization", "Bearer " + SharedKeycloak.adminToken()).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as("GET users/count: %s", response.body()).isEqualTo(200);
            return Integer.parseInt(response.body().strip());
        }
    }
}
