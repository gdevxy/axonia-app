package dev.axonia.broker.adapter.out.identity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Unit tests for {@link KeycloakOrganizationMembershipAdapter}.
 *
 * <p>
 * Uses {@link MockRestServiceServer} bound to a {@link RestClient.Builder} so that all HTTP expectations are verified
 * against the adapter's outbound calls without a live Keycloak, mirroring {@code KeycloakDirectoryAdapterTest}.
 *
 * <p>
 * <strong>Admin-path read invariant:</strong> this adapter reads the Keycloak admin API for the given {@code sub} only
 * and never participates in the RLS write path. The axonia organization id is the KC org {@code alias}, matching
 * {@code KeycloakIdentityBrokerAdapter}; see ADR-0002.
 */
class KeycloakOrganizationMembershipAdapterTest {

    private static final String BASE_URL = "http://keycloak.test";
    private static final String REALM = "test-realm";
    private static final String SUBJECT = "user-sub-123";
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String ORGS_ENDPOINT = BASE_URL + "/admin/realms/" + REALM + "/organizations/members/"
            + SUBJECT + "/organizations";
    private static final String ACCESS_TOKEN = "test-access-token";

    private MockRestServiceServer server;
    private KeycloakOrganizationMembershipAdapter adapter;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        var props = new KeycloakGroupsProperties(BASE_URL, REALM, "axonia-svc", "s3cr3t");
        adapter = new KeycloakOrganizationMembershipAdapter(KeycloakAdminClients.on(builder, props), props);
    }

    @Test
    void membershipsFor_mapsAliasToIdAndNameToDisplayName_andPassesBearerToken() {

        // given
        // The second org's display name differs from its alias in exactly the way the enterprise provisioner
        // produces (name "Globex", alias "globex"): the id must follow the alias, never the display name.
        expectTokenEndpoint();
        server.expect(requestTo(ORGS_ENDPOINT)).andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer " + ACCESS_TOKEN)).andRespond(withSuccess("""
                        [
                          {"id": "o1-uuid", "name": "acme-org-id", "alias": "acme",   "domains": []},
                          {"id": "o2-uuid", "name": "Globex",      "alias": "globex", "domains": []}
                        ]
                        """, MediaType.APPLICATION_JSON));

        // when
        var actual = adapter.membershipsFor(SUBJECT);

        // then
        server.verify();
        assertThat(actual).hasSize(2);
        assertThat(actual.get(0)).isEqualTo(new OrganizationMembership("acme", "acme-org-id"));
        assertThat(actual.get(1)).isEqualTo(new OrganizationMembership("globex", "Globex"));
    }

    @Test
    void membershipsFor_elementWithoutAlias_throwsIllegalStateException() {

        // given
        // Keycloak always persists an alias, so this cannot happen - but if it ever did, a membership with a null id
        // would flow on as the RLS key app.current_org. It has to fail loudly instead.
        expectTokenEndpoint();
        server.expect(requestTo(ORGS_ENDPOINT)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess("""
                [{"id": "o1-uuid", "name": "Aliasless", "domains": []}]
                """, MediaType.APPLICATION_JSON));

        // then
        assertThatThrownBy(() -> adapter.membershipsFor(SUBJECT)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("without an alias").hasMessageContaining("Aliasless");
    }

    @Test
    void membershipsFor_emptyArray_returnsEmptyList() {

        // given
        expectTokenEndpoint();
        server.expect(requestTo(ORGS_ENDPOINT)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // when
        var result = adapter.membershipsFor(SUBJECT);

        // then
        server.verify();
        assertThat(result).isEmpty();
    }

    @Test
    void membershipsFor_nullJsonBody_returnsEmptyList() {

        // given
        expectTokenEndpoint();
        server.expect(requestTo(ORGS_ENDPOINT)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("null", MediaType.APPLICATION_JSON));

        // when
        var result = adapter.membershipsFor(SUBJECT);

        // then
        server.verify();
        assertThat(result).isEmpty();
    }

    private void expectTokenEndpoint() {
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST)).andRespond(withSuccess("""
                {"access_token": "%s", "token_type": "Bearer", "expires_in": 300}
                """.formatted(ACCESS_TOKEN), MediaType.APPLICATION_JSON));
    }
}
