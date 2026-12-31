package dev.axonia.broker.adapter.out.keycloak;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import dev.axonia.RoleConnectedTestSupport;
import dev.axonia.SharedKeycloak;
import dev.axonia.identity.application.scim.ScimTokens;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Somebody a company's directory pushed under an address on a domain nobody has proven signs in through the company's
 * login. Their account and their token carry no address, and the company still knows them by the one its own login
 * asserted.
 */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DirectoryArrivalTest extends RoleConnectedTestSupport {

    private static final String COMPANY = "arrival-northwind";
    private static final String OTHER_COMPANY = "arrival-tailspin";
    private static final String LOGIN = "arrival-northwind-sso";
    private static final String OTHER_LOGIN = "arrival-tailspin-sso";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private static KeycloakRealm realm;

    @Autowired
    private ScimTokens scimTokens;

    @LocalServerPort
    private int port;

    private String directoryToken;

    @DynamicPropertySource
    static void keycloak(DynamicPropertyRegistry registry) {

        registry.add("axonia.idp.keycloak.base-url", SharedKeycloak::baseUrl);
        registry.add("axonia.idp.keycloak.realm", () -> KeycloakRealm.BROKERED);
        registry.add("axonia.idp.keycloak.client-id", () -> "axonia-svc");
        registry.add("axonia.idp.keycloak.client-secret", () -> "s3cr3t");
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> SharedKeycloak.issuer(KeycloakRealm.BROKERED));
    }

    @BeforeAll
    static void connectBothCompanies() {

        realm = new KeycloakRealm();
        realm.oidcConnection(LOGIN, LOGIN);
        realm.oidcConnection(OTHER_LOGIN, OTHER_LOGIN);
        realm.organization(COMPANY, LOGIN);
    }

    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() {
        realm.close();
    }

    @BeforeEach
    void theCompanyHasADirectory() throws SQLException {

        company(COMPANY, LOGIN);
        company(OTHER_COMPANY, OTHER_LOGIN);
        directoryToken = OrganizationScope.runAs(COMPANY, () -> scimTokens.generate(COMPANY, "directory", null));
    }

    @Test
    void somebodyTheDirectoryPushedTakesTheirOwnProfile() throws Exception {

        // given
        var address = "ada@arrival.example";
        var pushed = push(address);
        realm.upstreamPerson(address, address);

        try (var browser = new KeycloakBrowser()) {
            // when
            var subject = arrive(browser, LOGIN, address);
            var first = me(browser.enter(COMPANY));
            var again = me(browser.enter(COMPANY));

            // then
            assertThat(realm.account(subject).path("email").asString("")).isEmpty();
            assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
            assertThat(JSON.readTree(first.body()).path("email").asString()).isEqualTo(address);
            assertThat(again.statusCode()).isEqualTo(200);
            assertThat(profiles("scim_id = '" + pushed + "' AND user_id = '" + subject + "'")).isOne();
            assertThat(profiles("user_id = '" + subject + "' OR email = '" + address + "'")).isOne();
        }
    }

    @Test
    void somebodySwitchedOffBeforeTheyEverSignedInIsRefusedFromTheFirstRequest() throws Exception {

        // given
        var address = "grace@arrival.example";
        var pushed = push(address);
        switchOff(pushed);
        realm.upstreamPerson(address, address);

        try (var browser = new KeycloakBrowser()) {
            // when
            var subject = arrive(browser, LOGIN, address);
            var first = me(browser.enter(COMPANY));

            // then
            assertThat(first.statusCode()).as(first.body()).isEqualTo(403);
            assertThat(JSON.readTree(first.body()).path("code").asString()).isEqualTo("membership_ended");
            assertThat(profiles("scim_id = '" + pushed + "' AND NOT active")).isOne();
            assertThat(profiles("active AND (user_id = '" + subject + "' OR email = '" + address + "')")).isZero();
        }
    }

    @Test
    void anAddressAnotherCompanysLoginAssertsMatchesNobodyHere() throws Exception {

        // given
        var address = "joan@arrival.example";
        var pushed = push(address);
        realm.upstreamPerson(address, address);

        try (var browser = new KeycloakBrowser()) {
            // when
            var subject = arrive(browser, OTHER_LOGIN, address);
            var actual = me(browser.enter(COMPANY));

            // then
            assertThat(realm.linkName(subject, OTHER_LOGIN)).isEqualTo(address);
            assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
            assertThat(profiles("scim_id = '" + pushed + "' AND user_id IS NULL")).isOne();
            assertThat(profiles("user_id = '" + subject + "' AND email IS NULL")).isOne();
        }
    }

    /** Keycloak admits to an Organization by a proven address, so a person without one is a member by its own act. */
    private static String arrive(KeycloakBrowser browser, String login, String username) {

        var subject = browser.signIn(login, username).get("sub").asString();
        realm.removeWhenDone(subject);
        realm.join(subject);
        return subject;
    }

    private String push(String address) throws Exception {

        var pushed = scim("POST", "", """
                {"schemas":["urn:ietf:params:scim:schemas:core:2.0:User"],"userName":"%1$s","externalId":"%1$s",
                 "displayName":"Northwind Person","active":true,
                 "emails":[{"value":"%1$s","type":"work","primary":true}]}""".formatted(address));
        assertThat(pushed.statusCode()).as(pushed.body()).isEqualTo(201);
        return JSON.readTree(pushed.body()).path("id").asString();
    }

    private void switchOff(String scimId) throws Exception {

        var switched = scim("PATCH", "/" + scimId, """
                {"schemas":["urn:ietf:params:scim:api:messages:2.0:PatchOp"],
                 "Operations":[{"op":"replace","path":"active","value":false}]}""");
        assertThat(switched.statusCode()).as(switched.body()).isBetween(200, 204);
    }

    private HttpResponse<String> scim(String method, String path, String body)
            throws IOException, InterruptedException {

        return HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/scim/v2/Users" + path))
                .header("Authorization", "Bearer " + directoryToken).header("Content-Type", "application/scim+json")
                .method(method, HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> me(String token) throws IOException, InterruptedException {

        return HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/axonia/me"))
                        .header("Authorization", "Bearer " + token).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static long profiles(String condition) throws SQLException {
        return countAsOwner(
                "SELECT count(*) FROM identity_user WHERE organization_id = '" + COMPANY + "' AND (" + condition + ")");
    }

    private static void company(String id, String login) throws SQLException {

        asOwner("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES ('" + id
                + "', 'Northwind', 'ENTERPRISE', now(), now()) ON CONFLICT DO NOTHING");
        asOwner("INSERT INTO sso_connection (organization_id, protocol, provider, health, oidc_secret_expiry, "
                + "display_name, status, email_domains, keycloak_idp_alias, created_at, updated_at, version) SELECT '"
                + id + "', 'OIDC', 'GENERIC_OIDC', 'UNKNOWN', 'UNKNOWN', 'Login', 'ENABLED', '', '" + login
                + "', now(), now(), 0 WHERE NOT EXISTS (SELECT 1 FROM sso_connection WHERE keycloak_idp_alias = '"
                + login + "')");
    }
}
