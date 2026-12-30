package dev.axonia.broker.application;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import dev.axonia.RoleConnectedTestSupport;
import dev.axonia.identity.application.scim.ScimTokens;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The declared succession answering a real {@code POST /scim/v2/Users} through Postgres as {@code axonia_app}.
 * {@code DeclaredSuccessionAddressesTest} mocks both repositories and the open SCIM integration test mocks the port, so
 * this is the one run that reads {@code sso_connection} and {@code sso_connection_domain} under a SCIM request's scope:
 * a policy that hid either table from that scope, or a column a derived query no longer finds, would double the roster
 * here instead of adopting the member.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DeclaredSuccessionScimAdoptionTest extends RoleConnectedTestSupport {

    private static final String ORGANIZATION = "succession-scim-org";
    private static final String OLD_DOMAIN = "old.succession-scim.test";
    private static final String NEW_DOMAIN = "new.succession-scim.test";
    private static final String OLD_ALIAS = "succession-scim-old";
    private static final String NEW_ALIAS = "succession-scim-new";
    private static final String SUBJECT = "sub-grace-succession-scim";
    private static final String SCIM_ID = "scim-grace-succession";
    private static final String OLD_EMAIL = "grace@" + OLD_DOMAIN;
    private static final String NEW_EMAIL = "grace@" + NEW_DOMAIN;

    @LocalServerPort
    private int port;

    @Autowired
    private ScimTokens scimTokens;

    @Autowired
    private JsonMapper jsonMapper;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void seedAMemberWhoseConnectionIsBeingSucceeded() throws SQLException {

        asOwner("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES ('" + ORGANIZATION
                + "', 'Succession SCIM', 'ENTERPRISE', now(), now())");
        asOwner("INSERT INTO identity_user (organization_id, user_id, display_name, email, scim_id, active, arrival, "
                + "created_at, updated_at, version) VALUES ('" + ORGANIZATION + "', '" + SUBJECT
                + "', 'Grace Hopper', '" + OLD_EMAIL + "', '" + SCIM_ID + "', true, 'FIRST_SIGN_IN', now(), now(), 0)");
        seedConnection(OLD_ALIAS, OLD_DOMAIN, "NULL", "NULL", "NULL");
        seedConnection(NEW_ALIAS, NEW_DOMAIN,
                "(SELECT id FROM sso_connection WHERE keycloak_idp_alias = '" + OLD_ALIAS + "')",
                "now() + interval '30 days'", "'" + OLD_DOMAIN + "'");
    }

    @AfterEach
    void removeWhatThisClassWrote() throws SQLException {

        asOwner("DELETE FROM identity_user WHERE organization_id = '" + ORGANIZATION + "'");
        asOwner("DELETE FROM scim_token WHERE organization_id = '" + ORGANIZATION + "'");
        asOwner("DELETE FROM sso_connection WHERE keycloak_idp_alias = '" + NEW_ALIAS + "'");
        asOwner("DELETE FROM sso_connection WHERE keycloak_idp_alias = '" + OLD_ALIAS + "'");
        asOwner("DELETE FROM organization WHERE id = '" + ORGANIZATION + "'");
    }

    @Test
    void aPushFromTheSuccessorDirectoryAdoptsTheMemberItRenames() throws Exception {

        // given
        var token = OrganizationScope.runAs(ORGANIZATION,
                () -> scimTokens.generate(ORGANIZATION, "succession-scim", null));

        // when
        var actual = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/scim/v2/Users"))
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/scim+json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"schemas":["urn:ietf:params:scim:schemas:core:2.0:User"],
                         "userName":"%s","externalId":"entra-grace-001","displayName":"Grace B Hopper",
                         "active":true,"emails":[{"value":"%s","type":"work","primary":true}]}
                        """.formatted(NEW_EMAIL, NEW_EMAIL))).build(), HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(actual.statusCode()).isEqualTo(201);
        assertThat(jsonMapper.readTree(actual.body()).get("id").asString())
                .as("adoption answers with the resource the member already was").isEqualTo(SCIM_ID);
        assertThat(countAsOwner("SELECT count(*) FROM identity_user WHERE organization_id = '" + ORGANIZATION + "'"))
                .as("the roster must not double").isOne();
        assertThat(countAsOwner("SELECT count(*) FROM identity_user WHERE scim_id = '" + SCIM_ID + "' AND email = '"
                + NEW_EMAIL + "' AND user_id = '" + SUBJECT + "'"))
                .as("the member keeps their subject under the new address").isOne();
    }

    private static void seedConnection(String alias, String domain, String succeeds, String closesAt,
            String succeededDomain) throws SQLException {

        asOwner("INSERT INTO sso_connection (organization_id, protocol, provider, health, oidc_secret_expiry, "
                + "display_name, status, email_domains, keycloak_idp_alias, succeeds_connection_id, "
                + "succession_closes_at, created_at, updated_at, version) VALUES ('" + ORGANIZATION
                + "', 'OIDC', 'GENERIC_OIDC', 'UNKNOWN', 'UNKNOWN', '" + alias + "', 'ENABLED', '" + domain + "', '"
                + alias + "', " + succeeds + ", " + closesAt + ", now(), now(), 0)");
        asOwner("INSERT INTO sso_connection_domain (sso_connection_id, organization_id, domain, keycloak_idp_alias, "
                + "succeeded_domain, created_at, updated_at, version) SELECT id, '" + ORGANIZATION + "', '" + domain
                + "', '" + alias + "', " + succeededDomain + ", now(), now(), 0 FROM sso_connection "
                + "WHERE keycloak_idp_alias = '" + alias + "'");
    }
}
