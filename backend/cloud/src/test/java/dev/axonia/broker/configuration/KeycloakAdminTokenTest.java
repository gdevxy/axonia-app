package dev.axonia.broker.configuration;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import dev.axonia.SteppableClock;
import dev.axonia.broker.adapter.out.identity.KeycloakOrganizationMembershipAdapter;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * The service account's token belongs to the admin client, not to any one adapter: minted once, shared by every adapter
 * on the client, renewed a minute before it expires, and dropped when Keycloak answers 401.
 */
class KeycloakAdminTokenTest {

    private static final String BASE_URL = "http://kc";
    private static final String REALM = "axonia";
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String MEMBERSHIPS_URL = BASE_URL + "/admin/realms/" + REALM
            + "/organizations/members/u-1/organizations";
    private static final KeycloakGroupsProperties PROPS = new KeycloakGroupsProperties(BASE_URL, REALM, "axonia-svc",
            "s3cr3t");

    private final RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final SteppableClock clock = new SteppableClock(Instant.parse("2020-01-01T00:00:00Z"));
    private final RestClient admin = KeycloakAdminClients.on(builder, PROPS, clock);
    private final KeycloakOrganizationMembershipAdapter memberships = new KeycloakOrganizationMembershipAdapter(admin,
            PROPS);
    private final KeycloakOrganizationMembershipAdapter otherAdapter = new KeycloakOrganizationMembershipAdapter(admin,
            PROPS);

    @Test
    void theTokenRequestIsTheServiceAccountsClientCredentialsGrant() {

        // given
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string(containsString("grant_type=client_credentials")))
                .andExpect(content().string(containsString("client_id=axonia-svc")))
                .andExpect(content().string(containsString("client_secret=s3cr3t")))
                .andRespond(withSuccess(tokenJson("tok-1"), MediaType.APPLICATION_JSON));
        expectMemberships("tok-1");

        // when
        memberships.membershipsFor("u-1");

        // then
        server.verify();
    }

    @Test
    void adminCallsAcrossTwoAdaptersShareOneToken() {

        // given - one token request for two admin reads made by two adapters
        expectToken("tok-1");
        expectMemberships("tok-1");
        expectMemberships("tok-1");

        // when
        otherAdapter.membershipsFor("u-1");
        memberships.membershipsFor("u-1");

        // then
        server.verify();
    }

    @Test
    void a401DropsTheTokenSoTheNextCallMintsAFreshOne() {

        // given
        expectToken("tok-1");
        expectMemberships("tok-1");
        server.expect(requestTo(MEMBERSHIPS_URL)).andExpect(header("Authorization", "Bearer tok-1"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        expectToken("tok-2");
        expectMemberships("tok-2");

        // when / then - the call that met the 401 still fails; the next one carries a fresh token
        memberships.membershipsFor("u-1");
        assertThatThrownBy(() -> memberships.membershipsFor("u-1"))
                .isInstanceOf(HttpClientErrorException.Unauthorized.class);
        memberships.membershipsFor("u-1");
        server.verify();
    }

    @Test
    void theTokenIsRenewedOnlyOnceTheClockPassesAMinuteBeforeItExpires() {

        // given - a five-minute token: kept at exactly four minutes, renewed one nanosecond later
        expectToken("tok-1");
        expectMemberships("tok-1");
        expectMemberships("tok-1");
        expectToken("tok-2");
        expectMemberships("tok-2");

        // when
        memberships.membershipsFor("u-1");
        clock.advance(Duration.ofMinutes(4));
        memberships.membershipsFor("u-1");
        clock.advance(Duration.ofNanos(1));
        memberships.membershipsFor("u-1");

        // then
        server.verify();
    }

    private void expectToken(String token) {
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(tokenJson(token), MediaType.APPLICATION_JSON));
    }

    private void expectMemberships(String token) {
        server.expect(requestTo(MEMBERSHIPS_URL)).andExpect(header("Authorization", "Bearer " + token))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
    }

    private static String tokenJson(String token) {
        return "{\"access_token\":\"" + token + "\",\"token_type\":\"Bearer\",\"expires_in\":300}";
    }
}
