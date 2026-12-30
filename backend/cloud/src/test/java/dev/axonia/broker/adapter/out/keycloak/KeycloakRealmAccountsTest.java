package dev.axonia.broker.adapter.out.keycloak;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.RealmAccount;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * What {@link KeycloakRealmAccounts} sends and how it pages, against a stubbed Admin API. {@code
 * KeycloakRealmAccountsIntegrationTest} reads the real realm; this is where a full page, and therefore a second
 * request, can be staged at all.
 */
public class KeycloakRealmAccountsTest {

    private static final String BASE_URL = "http://kc";
    private static final String REALM = "axonia";
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String TOKEN_JSON = "{\"access_token\":\"tok\",\"token_type\":\"Bearer\",\"expires_in\":300}";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final KeycloakGroupsProperties PROPS = new KeycloakGroupsProperties(BASE_URL, REALM, "axonia-svc",
            "secret");

    private final RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final KeycloakRealmAccounts sut = new KeycloakRealmAccounts(KeycloakAdminClients.on(builder, PROPS), PROPS);

    @Test
    void readsEveryPageUntilAShortOne() {

        // given a full first page, which says more remain, and a short second one, which says none do
        expectToken();
        expectPage(0, users(0, KeycloakRealmAccounts.PAGE_SIZE));
        expectPage(KeycloakRealmAccounts.PAGE_SIZE, users(KeycloakRealmAccounts.PAGE_SIZE, 3));

        // when
        var accounts = sut.all();

        // then
        server.verify();
        assertThat(accounts).hasSize(KeycloakRealmAccounts.PAGE_SIZE + 3);
        assertThat(accounts.getLast().subject()).isEqualTo("user-" + (KeycloakRealmAccounts.PAGE_SIZE + 2));
    }

    @Test
    void anEmptyRealmIsOneRequest() {

        // given
        expectToken();
        expectPage(0, List.of());

        // when
        var accounts = sut.all();

        // then
        server.verify();
        assertThat(accounts).isEmpty();
    }

    @Test
    void readsTheFieldsAnAccountIsBuiltFrom() {

        // given
        expectToken();
        expectPage(0,
                List.of(Map.of("id", "kc-ada", "username", "ada", "email", "ada@example.test", "firstName", " Ada ",
                        "lastName", "Lovelace", "createdTimestamp", 1_700_000_000_000L, "enabled", true),
                        Map.of("id", "kc-svc", "username", "service-account-axonia-svc"),
                        Map.of("id", "kc-off", "username", "off", "enabled", false, "requiredActions",
                                List.of("VERIFY_EMAIL")),
                        Map.of("id", "kc-new", "username", "new", "requiredActions", List.of("UPDATE_PASSWORD"))));

        // when
        var accounts = sut.all();

        // then
        assertThat(accounts).containsExactly(
                new RealmAccount("kc-ada", "ada", "ada@example.test", "Ada Lovelace",
                        Instant.ofEpochMilli(1_700_000_000_000L), true, false),
                new RealmAccount("kc-svc", "service-account-axonia-svc", null, "service-account-axonia-svc", null, true,
                        false),
                new RealmAccount("kc-off", "off", null, "off", null, false, false),
                new RealmAccount("kc-new", "new", null, "new", null, true, true));
    }

    private void expectToken() {

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    }

    private void expectPage(int first, List<Map<String, Object>> users) {

        server.expect(requestTo(BASE_URL + "/admin/realms/" + REALM + "/users?first=" + first + "&max="
                + KeycloakRealmAccounts.PAGE_SIZE + "&briefRepresentation=false")).andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer tok"))
                .andRespond(withSuccess(JSON.writeValueAsString(users), MediaType.APPLICATION_JSON));
    }

    private static List<Map<String, Object>> users(int from, int count) {

        return IntStream.range(from, from + count).mapToObj(index -> {
            Map<String, Object> user = new HashMap<>();
            user.put("id", "user-" + index);
            user.put("username", "user" + index);
            return user;
        }).toList();
    }
}
