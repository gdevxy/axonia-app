package dev.axonia;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.testcontainers.containers.GenericContainer;

import dev.axonia.identity.application.User;
import dev.axonia.identity.application.UserMother;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The single test that exercises the REAL token path end to end: a live Keycloak (importing the committed dev realm)
 * issues a token, the resource server validates it against the container's issuer, and the JIT filter provisions the
 * caller. Everything else in the suite forges tokens - keep it that way; this test pays ~1 min of startup.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("DEV")
@Sql(scripts = {"/sql/cloud-cleanup.sql", "/sql/cleanup.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class KeycloakSmokeTest {

    static final GenericContainer<?> KEYCLOAK = SharedKeycloak.container();

    private final HttpClient http = HttpClient.newHttpClient();

    // Environment lookup instead of @LocalServerPort: the property name is stable
    // across Boot versions while the annotation's package moved in Boot 4.
    @Autowired
    private Environment environment;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void issuer(DynamicPropertyRegistry registry) {

        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", KeycloakSmokeTest::issuerUri);
    }

    @Test
    void me_withoutAToken() throws Exception {

        // when
        var actual = http.send(HttpRequest.newBuilder(URI.create(apiUrl("/axonia/me"))).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(actual.statusCode()).isEqualTo(401);
        assertThat(actual.headers().firstValue("content-type").orElse("")).contains("application/problem+json");
    }

    @Test
    void me_withARealKeycloakToken() throws Exception {

        // given
        // alice's token carries no org claim, so CurrentToken falls back to 'default'; the lifecycle gate now
        // requires that Organization to exist in the registry, same as every other Organization-bound caller.
        ensureOrganization("default");
        var token = passwordGrantToken("alice");

        // when
        var response = http.send(HttpRequest.newBuilder(URI.create(apiUrl("/axonia/me")))
                .header("Authorization", "Bearer " + token).GET().build(), HttpResponse.BodyHandlers.ofString());

        // then alice was JIT-provisioned from her token claims. Her picture claim's host (cdn.example.com) is not on
        // axonia.avatar.allowed-hosts, so nothing mirrors it: the claim is no longer persisted or rendered, so a real
        // Keycloak sign-in from an unmirrorable source yields initials, not a third-party URL.
        assertThat(response.statusCode()).isEqualTo(200);
        var actual = jsonMapper.readValue(response.body(), User.class);
        assertThat(actual).usingRecursiveAssertion()
                .isEqualTo(UserMother.any().email("alice@axonia.dev").avatarUrl(null).build());
        assertThat(actual.avatarUrl()).isNull();
    }

    @Test
    void me_withATokenCarryingTwoHundredDirectoryGroupsOfEachOfTwoConnections() throws Exception {

        // given
        ensureOrganization("default");
        var username = "many-groups-" + UUID.randomUUID();
        var groups = Stream.of("northwind-directory-1a2b3c4d:", "northwind-directory-5e6f7a8b:")
                .flatMap(alias -> Stream.generate(() -> alias + UUID.randomUUID()).limit(200)).toList();
        createPerson(username, groups);
        var token = passwordGrantToken(username);

        // when
        var response = http.send(HttpRequest.newBuilder(URI.create(apiUrl("/axonia/me")))
                .header("Authorization", "Bearer " + token).GET().build(), HttpResponse.BodyHandlers.ofString());

        // then
        assertThat(token).hasSizeGreaterThan(32 * 1024);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    @Test
    void loginPage_usesTheAxoniaTheme() throws Exception {

        // given the authorization endpoint for the SPA client. The client requires
        // PKCE (S256), so a valid code_challenge must be present or Keycloak 302s an
        // error redirect instead of rendering the login page. The challenge value is
        // only stored at this step (verified at token exchange), so a syntactically
        // valid RFC 7636 example challenge is enough to render the themed page.
        var authUrl = issuerUri() + "/protocol/openid-connect/auth?client_id=axonia-frontend&response_type=code"
                + "&scope=openid&redirect_uri=http://localhost:3000/auth/callback"
                + "&code_challenge=E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM&code_challenge_method=S256";

        // when
        var response = http.send(HttpRequest.newBuilder(URI.create(authUrl)).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        // then the page links the axonia login theme's resources
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).as("login page should reference the axonia login theme").contains("/login/axonia/");
    }

    @Test
    void accountConsole_usesTheAxoniaTheme() throws Exception {

        // when the account console is requested
        var response = http.send(HttpRequest.newBuilder(URI.create(issuerUri() + "/account/")).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        // then it links the axonia account theme's resources
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).as("account console should reference the axonia account theme")
                .contains("account/axonia/");
    }

    private String passwordGrantToken(String username) throws Exception {

        var form = "grant_type=password&client_id=" + SharedKeycloak.WEB_CLIENT + "&client_secret="
                + SharedKeycloak.WEB_CLIENT_SECRET + "&username=" + username + "&password=password&scope=openid";
        var response = http.send(HttpRequest.newBuilder(URI.create(issuerUri() + "/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).as("token endpoint response: %s", response.body()).isEqualTo(200);
        return jsonMapper.readTree(response.body()).get("access_token").asString();
    }

    private void createPerson(String username, List<String> groups) throws Exception {

        var person = Map.of("username", username, "enabled", true, "email", username + "@northwind.example",
                "emailVerified", true, "firstName", "Many", "lastName", "Groups", "attributes",
                Map.of("displayName", List.of("Many Groups"), "groups", groups), "credentials",
                List.of(Map.of("type", "password", "value", "password", "temporary", false)));
        var response = http.send(
                HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + "/admin/realms/axonia-dev/users"))
                        .header("Authorization", "Bearer " + SharedKeycloak.adminToken())
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonMapper.writeValueAsString(person))).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    }

    private void ensureOrganization(String organizationId) {
        var exists = jdbc.queryForList("SELECT id FROM organization WHERE id = ?", organizationId);
        if (exists.isEmpty()) {
            jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                    + " VALUES (?, ?, 'ENTERPRISE', now(), now())", organizationId, organizationId);
        }
    }

    private String apiUrl(String path) {

        return "http://localhost:" + environment.getProperty("local.server.port") + path;
    }

    private static String issuerUri() {

        return "http://%s:%d/realms/axonia-dev".formatted(KEYCLOAK.getHost(), KEYCLOAK.getMappedPort(8080));
    }
}
