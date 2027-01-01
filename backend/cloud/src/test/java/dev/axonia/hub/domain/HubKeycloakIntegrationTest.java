package dev.axonia.hub.domain;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;

import dev.axonia.SharedKeycloak;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.hub.application.CommunityConversion;
import dev.axonia.hub.application.CompanyService;
import dev.axonia.hub.application.ConversionRequest;
import dev.axonia.hub.application.CreateHubRequest;
import dev.axonia.hub.application.HubService;
import dev.axonia.hub.application.OpenCompanyRequest;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * The epic's load-bearing live-KC check: create a hub Organization, add a member, and verify a token re-scoped with
 * {@code organization:<slug>} carries {@code org=<slug>} — the exact claim the RLS layer keys on. Exercises the same
 * "re-scope" mechanism the frontend switcher and the hub create/join flows rely on.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("DEV")
@Tag("integration")
class HubKeycloakIntegrationTest {

    private static final String REALM = "axonia-dev";
    private static final String SLUG = "it-rust-hub";

    static final GenericContainer<?> KEYCLOAK = SharedKeycloak.container();

    @Autowired
    private IdentityOrganizations identityOrganizations;

    @Autowired
    private CompanyService companies;

    @Autowired
    private HubService hubs;

    @Autowired
    private CommunityConversion conversion;

    @Autowired
    private JsonMapper jsonMapper;

    private final HttpClient http = HttpClient.newHttpClient();

    private Set<String> organizationsBefore;

    @BeforeEach
    void rememberTheOrganizations() throws Exception {
        organizationsBefore = organizationIds();
    }

    @AfterEach
    void leaveKeycloakAsFound() throws Exception {
        SecurityContextHolder.clearContext();
        var added = organizationIds();
        added.removeAll(organizationsBefore);
        for (var id : added) {
            assertThat(admin("DELETE", "/organizations/" + id, null).statusCode()).isEqualTo(204);
        }
    }

    @DynamicPropertySource
    static void keycloakProperties(DynamicPropertyRegistry registry) {
        registry.add("axonia.idp.keycloak.base-url",
                () -> "http://%s:%d".formatted(KEYCLOAK.getHost(), KEYCLOAK.getMappedPort(8080)));
        registry.add("axonia.idp.keycloak.realm", () -> REALM);
        // Service account credentials match axonia-dev-realm.json (client axonia-svc, secret s3cr3t)
        registry.add("axonia.idp.keycloak.client-id", () -> "axonia-svc");
        registry.add("axonia.idp.keycloak.client-secret", () -> "s3cr3t");
        // JwtDecoder bean is required even though no JWT is decoded in this test.
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> "http://%s:%d/realms/%s".formatted(KEYCLOAK.getHost(), KEYCLOAK.getMappedPort(8080), REALM));
    }

    @Test
    void createOrgAddMemberThenRescopedTokenCarriesTheOrgClaim() throws Exception {
        // given — a hub org exists and alice is a member
        var keycloakOrgId = identityOrganizations.ensureHubOrganization(SLUG, "IT Rust Hub");
        identityOrganizations.addMember(keycloakOrgId, userId("alice"));

        // when — alice re-authorizes scoped to the hub (what signinRedirect({scope}) does)
        var token = passwordGrantToken("alice", "openid organization:" + SLUG);

        // then — the signed org claim IS the hub slug (== registry id == RLS key)
        assertThat(orgClaim(token)).isEqualTo(SLUG);

        // and — idempotency: repeating both calls must not throw
        var again = identityOrganizations.ensureHubOrganization(SLUG, "IT Rust Hub");
        assertThat(again).isEqualTo(keycloakOrgId);
        identityOrganizations.addMember(keycloakOrgId, userId("alice"));
    }

    @Test
    void nonMemberRescopeYieldsNoOrgClaim() throws Exception {
        // given — the hub exists and bob never joined it; with no such org Keycloak refuses the scope outright
        identityOrganizations.ensureHubOrganization(SLUG, "IT Rust Hub");

        // when
        var token = passwordGrantToken("bob", "openid organization:" + SLUG);

        // then — Keycloak ignores the unmatched scope: fail-closed, no org claim
        assertThat(orgClaim(token)).isNull();
    }

    @Test
    void deleteHubOrganizationIsIdempotentAndFreesTheAliasForFreshCreate() throws Exception {
        // given — a hub org exists and alice is a member
        var alias = "kc-del-hub";
        var orgId = identityOrganizations.createFreshHubOrganization(alias, "KC Delete Hub");
        identityOrganizations.addMember(orgId, userId("alice"));

        // when — the org is deleted
        identityOrganizations.deleteHubOrganization(alias);

        // then — a second delete is a no-op, not a throw (404-tolerant)
        assertDoesNotThrow(() -> identityOrganizations.deleteHubOrganization(alias));

        // and — the alias is free again: a fresh create under the same alias succeeds
        var recreatedId = identityOrganizations.createFreshHubOrganization(alias, "KC Delete Hub");
        assertThat(recreatedId).isNotNull();
    }

    @Test
    void createFreshHubOrganizationReplacesAStaleOrgWithADifferentId() throws Exception {
        // given — a stale org exists under the alias, with a member riding along
        var alias = "kc-stale-hub";
        var staleId = identityOrganizations.createFreshHubOrganization(alias, "KC Stale Hub");
        identityOrganizations.addMember(staleId, userId("bob"));

        // when — fresh-create is invoked again for the same alias
        var freshId = identityOrganizations.createFreshHubOrganization(alias, "KC Stale Hub");

        // then — a different org id: the stale org (and its member) was replaced, not reused
        assertThat(freshId).isNotEqualTo(staleId);
    }

    @Test
    void twoCompaniesMayHaveOneName() throws Exception {
        // given
        signIn("alice");
        var first = companies.open(new OpenCompanyRequest("Northwind", "Platform Guild")).id();
        signIn("bob");

        // when
        var second = companies.open(new OpenCompanyRequest("Northwind", "Platform Guild")).id();

        // then
        assertThat(orgClaim(passwordGrantToken("alice", "openid organization:" + first))).isEqualTo(first);
        assertThat(orgClaim(passwordGrantToken("bob", "openid organization:" + second))).isEqualTo(second);
    }

    @Test
    void twoPrivateCommunitiesMayHaveOneName() throws Exception {
        // given
        signIn("alice");
        var first = hubs.create(new CreateHubRequest("Rust Circle", null, HubVisibility.PRIVATE)).id();
        signIn("bob");

        // when
        var second = hubs.create(new CreateHubRequest("Rust Circle", null, HubVisibility.PRIVATE)).id();

        // then
        assertThat(orgClaim(passwordGrantToken("alice", "openid organization:" + first))).isEqualTo(first);
        assertThat(orgClaim(passwordGrantToken("bob", "openid organization:" + second))).isEqualTo(second);
    }

    @Test
    void aConvertedCommunityKeepsItsSessionsAndTakesNobodyAlongUnseen() throws Exception {
        // given - bob is a member at Keycloak alone
        signIn("alice");
        var id = hubs.create(new CreateHubRequest("Platform Guild", null, HubVisibility.PRIVATE)).id();
        identityOrganizations.addMember(identityOrganizations.ensureHubOrganization(id, "Platform Guild"),
                userId("bob"));
        assertThat(identityOrganizations.memberSubjects(id)).containsExactlyInAnyOrder(userId("alice"), userId("bob"));
        signIn("alice", id);

        // when
        conversion.convert(id, new ConversionRequest("Northwind", Set.of(userId("alice")), Set.of()));

        // then
        assertThat(identityOrganizations.memberSubjects(id)).containsExactly(userId("alice"));
        assertThat(orgClaim(passwordGrantToken("alice", "openid organization:" + id))).isEqualTo(id);
        assertThat(orgClaim(passwordGrantToken("bob", "openid organization:" + id))).isNull();
        assertThat(jsonMapper.readTree(admin("GET", "/organizations?q=alias:" + id, null).body()).get(0)
                .get("description").asString()).isEqualTo("Northwind");
    }

    @Test
    void anOrganizationMayTakeANameAnotherHas() throws Exception {
        // given
        identityOrganizations.createFreshHubOrganization("it-first", "Southwind");
        identityOrganizations.createFreshHubOrganization("it-second", "Northwind");

        // when / then
        assertDoesNotThrow(() -> identityOrganizations.renameHubOrganization("it-second", "Southwind"));
    }

    /** Organizations made before carry the typed name at Keycloak until they are renamed. */
    @Test
    void anOrganizationCarryingItsPlainNameStandsBesideANewOneOfThatName() throws Exception {
        // given
        plainlyNamed("it-plain", "Northwind");

        // when
        var created = identityOrganizations.createFreshHubOrganization("it-created", "Northwind");
        var ensured = identityOrganizations.ensureHubOrganization("it-ensured", "Northwind");
        var plain = identityOrganizations.ensureHubOrganization("it-plain", "Northwind");
        identityOrganizations.addMember(plain, userId("alice"));
        identityOrganizations.renameHubOrganization("it-plain", "Southwind");
        identityOrganizations.renameHubOrganization("it-created", "Southwind");

        // then
        assertThat(Set.of(created, ensured, plain)).hasSize(3);
        assertThat(orgClaim(passwordGrantToken("alice", "openid organization:it-plain"))).isEqualTo("it-plain");
    }

    /** An Organization id can read like the name somebody once typed. */
    @Test
    void aPlainNameThatReadsLikeAnotherOrganizationsIdIsNoObstacle() throws Exception {
        // given
        plainlyNamed("it-plain", "it-northwind");

        // when / then
        assertDoesNotThrow(() -> identityOrganizations.ensureHubOrganization("it-northwind", "Northwind"));
    }

    private void plainlyNamed(String alias, String name) throws Exception {
        var body = """
                {"name":"%s","alias":"%s","domains":[{"name":"%s.hub.invalid"}]}""".formatted(name, alias, alias);
        assertThat(admin("POST", "/organizations", body).statusCode()).isEqualTo(201);
    }

    private void signIn(String username) throws Exception {
        signIn(username, null);
    }

    private void signIn(String username, String organizationId) throws Exception {
        var jwt = Jwt.withTokenValue("token-" + username).header("alg", "none").subject(userId(username))
                .claims(claims -> {
                    if (organizationId != null) {
                        claims.put("org", organizationId);
                    }
                }).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private Set<String> organizationIds() throws Exception {
        var ids = new HashSet<String>();
        jsonMapper.readTree(admin("GET", "/organizations?max=1000", null).body())
                .forEach(organization -> ids.add(organization.get("id").asString()));
        return ids;
    }

    private HttpResponse<String> admin(String method, String path, String body) throws Exception {
        var publisher = body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body);
        return http.send(HttpRequest.newBuilder(URI.create(kcBase() + "/admin/realms/" + REALM + path))
                .header("Authorization", "Bearer " + adminToken()).header("Content-Type", "application/json")
                .method(method, publisher).build(), HttpResponse.BodyHandlers.ofString());
    }

    private String kcBase() {
        return "http://%s:%d".formatted(KEYCLOAK.getHost(), KEYCLOAK.getMappedPort(8080));
    }

    /** Master-realm admin token via password grant on admin-cli — same helper as SsoBrokerIntegrationTest. */
    private String adminToken() throws Exception {
        var form = "grant_type=password&client_id=admin-cli&username=admin&password=admin";
        var response = http
                .send(HttpRequest.newBuilder(URI.create(kcBase() + "/realms/master/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("admin token endpoint: %s", response.body()).isEqualTo(200);
        return jsonMapper.readTree(response.body()).get("access_token").asString();
    }

    /** Resolve a seeded realm user's id (== the JWT sub) via the Admin API. */
    private String userId(String username) throws Exception {
        var response = http.send(
                HttpRequest
                        .newBuilder(URI
                                .create(kcBase() + "/admin/realms/" + REALM + "/users?exact=true&username=" + username))
                        .header("Authorization", "Bearer " + adminToken()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET users?username=%s: %s", username, response.body()).isEqualTo(200);
        return jsonMapper.readTree(response.body()).get(0).get("id").asString();
    }

    /**
     * Access token for a seeded realm user on the web client (direct access grants are enabled in the dev realm). That
     * client is confidential since ADR-0036, so this authenticates with its secret as well; without it the token
     * endpoint answers {@code 401 unauthorized_client}. Seeded users' password is the literal {@code password} (not
     * username==password) — same credential {@link dev.axonia.KeycloakSmokeTest} uses.
     */
    private String passwordGrantToken(String username, String scope) throws Exception {
        var form = "grant_type=password&client_id=%s&client_secret=%s&username=%s&password=password&scope=%s".formatted(
                SharedKeycloak.WEB_CLIENT, SharedKeycloak.WEB_CLIENT_SECRET, username,
                java.net.URLEncoder.encode(scope, StandardCharsets.UTF_8));
        var response = http.send(
                HttpRequest.newBuilder(URI.create(kcBase() + "/realms/" + REALM + "/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("token endpoint: %s", response.body()).isEqualTo(200);
        return jsonMapper.readTree(response.body()).get("access_token").asString();
    }

    private String orgClaim(String jwt) throws Exception {
        var payload = new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]), StandardCharsets.UTF_8);
        var node = jsonMapper.readTree(payload).get("org");
        return node == null ? null : node.asString();
    }
}
