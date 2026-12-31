package dev.axonia.broker.domain;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;

import dev.axonia.SharedKeycloak;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerConnectionSpec;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheckSpec;
import dev.axonia.identity.api.IdpProvider;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * Live Keycloak Admin-API integration test for the SSO broker provisioning path.
 *
 * <p>
 * Spins up Keycloak with the Organizations feature enabled, imports the committed dev realm, then exercises
 * {@link IdentityBrokerAdmin#upsertConnection} and {@link IdentityBrokerAdmin#removeConnection} against the real Admin
 * REST API. This covers the OIDC branch only; the SAML branch, including live verification of the
 * {@code saml-user-attribute-idp-mapper} type and its {@code attribute.name} config key, is proven by
 * {@code KeycloakSamlBrokerIntegrationTest}.
 *
 * <p>
 * Tagged {@code integration} so it can be excluded from developer fast-loops ({@code mvn -Dgroups=!integration test})
 * while still running in the full gate ({@code mvn clean install} has no tag filter). This mirrors the convention used
 * by {@code KeycloakSmokeTest} (unfiltered in the default surefire run).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("DEV")
@Tag("integration")
class SsoBrokerIntegrationTest {

    private static final String ALIAS = "acme-test-oidc";
    private static final String ORGANIZATION = "acme";
    private static final String REALM = "axonia-dev";

    static final GenericContainer<?> KEYCLOAK = SharedKeycloak.container();

    @Autowired
    private IdentityBrokerAdmin brokerAdmin;

    @Autowired
    private JsonMapper jsonMapper;

    private final HttpClient http = HttpClient.newHttpClient();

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

    @AfterEach
    void leaveTheSharedRealmAsItWasFound() throws Exception {

        brokerAdmin.removeConnection(ORGANIZATION, List.of(ALIAS));
        var token = adminToken();
        var organizations = "/admin/realms/" + REALM + "/organizations";
        for (var organization : jsonMapper.readTree(adminGet(token, organizations + "?search=" + ORGANIZATION))) {
            if (ORGANIZATION.equals(organization.get("name").asString())) {
                adminDelete(token, organizations + "/" + organization.get("id").asString());
            }
        }
    }

    // -------------------------------------------------------------------------
    // Create path: Organization, IdP, mappers, org↔idp link
    // -------------------------------------------------------------------------

    @Test
    void upsertConnection_provisionsOrganizationAndIdentityProvider() throws Exception {

        // when
        brokerAdmin.upsertConnection(oidcSpec());

        // then
        // assert — Organization exists
        var adminToken = adminToken();
        var orgs = adminGet(adminToken, "/admin/realms/" + REALM + "/organizations?search=" + ORGANIZATION);
        var orgList = jsonMapper.readTree(orgs);
        assertThat(orgList.isArray()).isTrue();
        // ?search= is a substring match and the realm is shared with the other Keycloak tests, so index 0 is whichever
        // of acme / acme-saml / customer-acme the server happened to order first. Pick the exact name.
        var matchingOrg = orgList.valueStream().filter(node -> ORGANIZATION.equals(node.get("name").asString()))
                .findFirst().orElse(null);
        assertThat(matchingOrg).as("expected an organization named %s", ORGANIZATION).isNotNull();

        // assert — Identity provider exists with correct providerId
        var idpJson = adminGet(adminToken, "/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS);
        var idp = jsonMapper.readTree(idpJson);
        assertThat(idp.get("providerId").asString()).isEqualTo("oidc");
        assertThat(idp.get("alias").asString()).isEqualTo(ALIAS);
        assertThat(idp.get("enabled").asBoolean()).isTrue();

        // assert — email domain is registered on the organization
        var orgId = matchingOrg.get("id").asString();
        var orgDetail = adminGet(adminToken, "/admin/realms/" + REALM + "/organizations/" + orgId);
        var org = jsonMapper.readTree(orgDetail);
        var domains = org.get("domains");
        assertThat(domains).isNotNull();
        assertThat(domains.isArray()).isTrue();
        var hasDomain = false;
        for (var d : domains) {
            if ("acme.example".equals(d.get("name").asString())) {
                hasDomain = true;
                break;
            }
        }
        assertThat(hasDomain).as("organization must have domain acme.example").isTrue();

        // assert - since Keycloak 26.8 the domain itself names the provider an address on it is sent to
        var routed = domains.valueStream().filter(d -> "acme.example".equals(d.path("name").asString(""))).findFirst()
                .orElseThrow();
        assertThat(routed.path("identityProviderAlias").asString("")).isEqualTo(ALIAS);
        assertThat(routed.path("autoRedirect").asBoolean(false)).isTrue();

        // assert - the provider is linked to that organization as the MANAGED link provisioning writes
        var link = idp.path("organizationLinks").valueStream()
                .filter(l -> orgId.equals(l.path("organizationId").asString(""))).findFirst().orElseThrow();
        assertThat(link.path("membershipType").asString("")).isEqualTo("MANAGED");
        assertThat(link.path("autoMembership").asBoolean(false)).isTrue();
    }

    // -------------------------------------------------------------------------
    // Idempotency: second upsert must not 500 (mapper 409 + org-link 409 tolerated)
    // -------------------------------------------------------------------------

    @Test
    void upsertConnection_isIdempotentOnSecondCall() {

        // given
        brokerAdmin.upsertConnection(oidcSpec());

        // then
        // Second upsert of the same alias triggers: PUT (not POST) for the IdP,
        // a GET-then-reconcile of each mapper (identical mappers are left alone, drifted
        // ones are deleted and recreated), and 409 for org-idp link (already linked).
        // All must complete without exception.
        assertThatNoException().isThrownBy(() -> brokerAdmin.upsertConnection(oidcSpec()));
    }

    // -------------------------------------------------------------------------
    // The two silent failures of roadmap 0032, guarded forever
    // -------------------------------------------------------------------------

    @Test
    void upsertConnection_provisionsOnlyMapperTypesKeycloakSupports() throws Exception {

        // given
        brokerAdmin.upsertConnection(oidcSpec());
        var adminToken = adminToken();

        // when
        var supported = jsonMapper.readTree(adminGet(adminToken,
                "/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS + "/mapper-types"));
        var mappers = jsonMapper.readTree(
                adminGet(adminToken, "/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS + "/mappers"));

        // then - Keycloak stores unknown mapper types verbatim and never runs them; a 201 proves nothing
        assertThat(mappers.size()).isGreaterThanOrEqualTo(4);
        for (var mapper : mappers) {
            var type = mapper.get("identityProviderMapper").asString();
            assertThat(supported.has(type))
                    .as("mapper %s has type %s, which Keycloak does not support on this connection",
                            mapper.get("name").asString(), type)
                    .isTrue();
        }
    }

    @Test
    void upsertConnection_importsOnlyAttributesTheUserProfileDeclares() throws Exception {

        // given
        brokerAdmin.upsertConnection(oidcSpec());
        var adminToken = adminToken();
        var profile = jsonMapper.readTree(adminGet(adminToken, "/admin/realms/" + REALM + "/users/profile"));
        var declared = new HashSet<String>();
        var multivaluedGroups = false;
        for (var attribute : profile.get("attributes")) {
            declared.add(attribute.get("name").asString());
            if ("groups".equals(attribute.get("name").asString())) {
                multivaluedGroups = attribute.has("multivalued") && attribute.get("multivalued").asBoolean();
            }
        }

        // when
        var mappers = jsonMapper.readTree(
                adminGet(adminToken, "/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS + "/mappers"));

        // then - the declarative user profile silently discards writes to undeclared attributes
        for (var mapper : mappers) {
            var imported = mapper.get("config").get("user.attribute");
            if (imported == null) {
                continue;
            }
            assertThat(declared).as("attribute %s must be declared or its import is discarded", imported.asString())
                    .contains(imported.asString());
        }
        assertThat(multivaluedGroups).as("groups must be declared multivalued").isTrue();
    }

    @Test
    void verifyConnection_reportsHealthyAfterProvisioningAndUnhealthyAfterProfileDrift() throws Exception {

        // given
        brokerAdmin.upsertConnection(oidcSpec());
        var adminToken = adminToken();

        // then - freshly provisioned connection verifies clean
        var check = brokerAdmin.verifyConnection(oidcCheckSpec());
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();

        // when the realm drifts: the groups declaration is renamed out-of-band
        var originalProfile = adminGet(adminToken, "/admin/realms/" + REALM + "/users/profile");
        try {
            var tree = jsonMapper.readTree(originalProfile);
            for (var attribute : tree.get("attributes")) {
                if ("groups".equals(attribute.get("name").asString())) {
                    ((ObjectNode) attribute).put("name", "groups-renamed");
                }
            }
            adminPut(adminToken, "/admin/realms/" + REALM + "/users/profile", jsonMapper.writeValueAsString(tree));

            // then verification reports the drift instead of staying green
            var afterDrift = brokerAdmin.verifyConnection(oidcCheckSpec());
            assertThat(afterDrift.healthy()).isFalse();
            assertThat(afterDrift.detail()).contains("groups");
        } finally {
            adminPut(adminToken, "/admin/realms/" + REALM + "/users/profile", originalProfile);
        }
    }

    // -------------------------------------------------------------------------
    // Remove path: IdP gone after removeConnection; 404 no-op is safe
    // -------------------------------------------------------------------------

    @Test
    void removeConnection_deletesIdentityProvider() throws Exception {

        // given
        brokerAdmin.upsertConnection(oidcSpec());
        var adminToken = adminToken();

        // confirm the IdP exists before deletion
        var before = adminGetStatus(adminToken, "/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS);
        assertThat(before).isEqualTo(200);

        // when
        brokerAdmin.removeConnection(ORGANIZATION, List.of(ALIAS));

        // then
        // assert gone
        var after = adminGetStatus(adminToken, "/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS);
        assertThat(after).isEqualTo(404);
    }

    @Test
    void removeConnection_isNoOpWhenIdpAbsent() {

        // then
        // Calling removeConnection on an alias that was never provisioned must not throw.
        assertThatNoException()
                .isThrownBy(() -> brokerAdmin.removeConnection(ORGANIZATION, List.of("never-existed-alias")));
    }

    // -------------------------------------------------------------------------
    // Organization identity: Keycloak enforces uniqueness on alias, not name
    // -------------------------------------------------------------------------

    @Test
    void upsertConnection_reusesOrganizationWhoseNameDiffersFromAlias() throws Exception {

        // given
        // What the enterprise provisioner produces when --name is capitalised: display name "Beta", alias "beta".
        // Matching on name never found this org, and the create that followed was rejected by Keycloak with
        // 409 "A organization with the same alias already exists", surfacing to an administrator as a 500.
        var adminToken = adminToken();
        adminPost(adminToken, "/admin/realms/" + REALM + "/organizations",
                "{\"name\":\"Beta\",\"alias\":\"beta\",\"domains\":[{\"name\":\"beta.example\"}]}");

        // when
        var spec = BrokerConnectionSpec.builder().organizationId("beta").baseAlias("beta-test-oidc")
                .routes(List.of(new BrokerRoute("beta.example", "beta-test-oidc"))).protocol(SsoProtocol.OIDC)
                .displayName("Beta Test OIDC").organizationDomains(List.of("beta.example"))
                .provider(IdpProvider.GENERIC_OIDC).providerConfig(Map.of("issuer", "https://dummy-idp.beta.example",
                        "clientId", "axonia", "clientSecret", "dummy"))
                .build();

        // then
        assertThatNoException().isThrownBy(() -> brokerAdmin.upsertConnection(spec));
        // the pre-existing org was reused, not duplicated, and its display name was left untouched
        var actual = jsonMapper.readTree(adminGet(adminToken, "/admin/realms/" + REALM + "/organizations?search=beta"));
        assertThat(actual.size()).isEqualTo(1);
        assertThat(actual.get(0).get("alias").asString()).isEqualTo("beta");
        assertThat(actual.get(0).get("name").asString()).isEqualTo("Beta");
    }

    @Test
    void upsertAndVerify_findOrganizationWhoseNameAndDomainsShareNothingWithItsAlias() throws Exception {

        // given
        // The exact shape enterprise provisioning writes: name is the display name, alias is the organization id,
        // and the domains are the customer's real ones. Nothing about that organization contains its alias as a
        // substring, which is what made the old ?search= lookup - a name-and-domain match, never an alias match -
        // return nothing and report "organization delta-corp is not present in the realm" for an org that existed.
        // The sibling test above used alias "beta" under name "Beta", so ?search= matched by accident and it
        // passed against the broken lookup. This one cannot.
        var adminToken = adminToken();
        adminPost(adminToken, "/admin/realms/" + REALM + "/organizations",
                "{\"name\":\"Contoso Industries\",\"alias\":\"delta-corp\","
                        + "\"domains\":[{\"name\":\"contoso.example\"}]}");
        var spec = BrokerConnectionSpec.builder().organizationId("delta-corp").baseAlias("delta-test-oidc")
                .routes(List.of(new BrokerRoute("contoso.example", "delta-test-oidc"))).protocol(SsoProtocol.OIDC)
                .displayName("Delta Test OIDC").organizationDomains(List.of("contoso.example"))
                .provider(IdpProvider.GENERIC_OIDC).providerConfig(Map.of("issuer", "https://dummy-idp.contoso.example",
                        "clientId", "axonia", "clientSecret", "dummy"))
                .build();

        // when
        brokerAdmin.upsertConnection(spec);

        // then - the pre-existing organization was reused, not duplicated, and kept its display name
        var actual = jsonMapper
                .readTree(adminGet(adminToken, "/admin/realms/" + REALM + "/organizations?q=alias:delta-corp"));
        assertThat(actual.size()).isEqualTo(1);
        assertThat(actual.get(0).get("name").asString()).isEqualTo("Contoso Industries");

        // and - verification finds the same organization rather than declaring it absent
        var check = brokerAdmin.verifyConnection(ConnectionCheckSpec.builder().organizationId("delta-corp")
                .baseAlias("delta-test-oidc").routes(List.of(new BrokerRoute("contoso.example", "delta-test-oidc")))
                .protocol(SsoProtocol.OIDC).provider(IdpProvider.GENERIC_OIDC).build());
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();
    }

    @Test
    void createOrganization_setsAliasExplicitly() throws Exception {

        // given
        var adminToken = adminToken();

        // when
        brokerAdmin.upsertConnection(oidcSpec());

        // then
        // alias is what the next upsert matches on, so it must equal the axonia organization id.
        // Characterization only: Keycloak defaults alias to name, so a create that omitted alias would also pass
        // here. The assertion that discriminates the explicit alias lives in the unit test
        // (KeycloakIdentityBrokerAdapterTest.upsertConnection_organizationAbsent_createsItWithAnExplicitAlias).
        // Matched on the exact alias rather than on the size of the search result: ?search= is a substring match, and
        // the realm is shared with every other Keycloak test, several of which create organizations whose alias
        // contains this one (acme-saml, customer-acme). Asserting the alias appears exactly once still catches the
        // duplicate-create this test cares about, without depending on an otherwise-empty realm.
        var actual = jsonMapper
                .readTree(adminGet(adminToken, "/admin/realms/" + REALM + "/organizations?search=" + ORGANIZATION));
        var aliases = new ArrayList<String>();
        actual.forEach(organization -> aliases.add(organization.get("alias").asString()));
        assertThat(aliases).containsOnlyOnce(ORGANIZATION);
    }

    @Test
    void keycloakDefaultsAliasToNameWhenAnOrganizationIsCreatedWithoutOne() throws Exception {

        // given
        // Settles whether KeycloakOrganizationMembershipAdapter still needs its alias-else-name fallback: if
        // Keycloak itself always persists an alias, no organization - however created - can ever read back without one.
        var adminToken = adminToken();
        adminPost(adminToken, "/admin/realms/" + REALM + "/organizations",
                "{\"name\":\"gamma\",\"domains\":[{\"name\":\"gamma.example\"}]}");

        // when
        var actual = jsonMapper
                .readTree(adminGet(adminToken, "/admin/realms/" + REALM + "/organizations?search=gamma"));

        // then
        assertThat(actual.size()).isEqualTo(1);
        assertThat(actual.get(0).get("alias").asString()).isEqualTo("gamma");
    }

    /**
     * The path a connection with no routable domain takes, against the real server rather than a stub.
     *
     * <p>
     * It provisions the connection's base alias linked to its Organization but routed to by no domain, which is what
     * proves the customer's credentials and mapper set even before any domain of theirs is verified. Every other test
     * here passes at least one route, so nothing had ever asked Keycloak 26.6 whether it accepts an Organization
     * created with an empty {@code domains} array - which is exactly what that path posts when the Organization does
     * not exist yet. It does: the create returns its Location header, and the organization reads back carrying no
     * domains key at all.
     *
     * <p>
     * {@code ownedAliases} names the alias for the same reason the other methods here do: the realm is shared, so a
     * re-run against a container that already holds this provider must re-upsert rather than be refused.
     */
    @Test
    void aConnectionWithNoRoutableDomainProvisionsAgainstARealKeycloak() throws Exception {

        // given - an organization id no other test uses, so this really is the org-absent create branch
        var adminToken = adminToken();
        var organizationId = "epsilon";
        var alias = "epsilon-test-oidc";

        // when
        brokerAdmin.upsertConnection(BrokerConnectionSpec.builder().organizationId(organizationId).baseAlias(alias)
                .routes(List.of()).protocol(SsoProtocol.OIDC).displayName("Epsilon Test OIDC")
                .organizationDomains(List.of()).provider(IdpProvider.GENERIC_OIDC).providerConfig(Map.of("issuer",
                        "https://dummy-idp.epsilon.example", "clientId", "axonia", "clientSecret", "dummy"))
                .ownedAliases(List.of(alias)).build());

        // then - Keycloak accepted an Organization carrying no domain at all
        var organizations = jsonMapper
                .readTree(adminGet(adminToken, "/admin/realms/" + REALM + "/organizations?q=alias:" + organizationId));
        assertThat(organizations.size()).isEqualTo(1);
        // Measured on 26.6: the create is accepted, and the organization reads back with no domains key at all
        // rather than an echoed empty array.
        assertThat(organizations.get(0).has("domains")).isFalse();

        // and - the provider exists on the base alias, linked to that organization as a MANAGED link, and with no
        // domain on the organization there is nothing that could route an address to it
        var organizationKcId = organizations.get(0).get("id").asString();
        var idp = jsonMapper
                .readTree(adminGet(adminToken, "/admin/realms/" + REALM + "/identity-provider/instances/" + alias));
        var link = idp.path("organizationLinks").valueStream()
                .filter(l -> organizationKcId.equals(l.path("organizationId").asString(""))).findFirst().orElseThrow();
        assertThat(link.path("membershipType").asString("")).isEqualTo("MANAGED");
        assertThat(link.path("autoMembership").asBoolean(false)).isTrue();
        var check = brokerAdmin
                .verifyConnection(ConnectionCheckSpec.builder().organizationId(organizationId).baseAlias(alias)
                        .routes(List.of()).protocol(SsoProtocol.OIDC).provider(IdpProvider.GENERIC_OIDC).build());
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();

        brokerAdmin.removeConnection(organizationId, List.of(alias));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private ConnectionCheckSpec oidcCheckSpec() {
        return ConnectionCheckSpec.builder().organizationId(ORGANIZATION).baseAlias(ALIAS)
                .routes(List.of(new BrokerRoute("acme.example", ALIAS))).protocol(SsoProtocol.OIDC)
                .provider(IdpProvider.GENERIC_OIDC).build();
    }

    private BrokerConnectionSpec oidcSpec() {
        // Dummy OIDC issuer — the adapter only POSTs this as config; it is never resolved.
        // ownedAliases names ALIAS: it is reused across several test methods against the same shared Keycloak
        // container, so a later method's call legitimately re-upserts what an earlier method already provisioned.
        return BrokerConnectionSpec.builder().organizationId(ORGANIZATION).baseAlias(ALIAS)
                .routes(List.of(new BrokerRoute("acme.example", ALIAS))).protocol(SsoProtocol.OIDC)
                .displayName("Acme Test OIDC").organizationDomains(List.of("acme.example"))
                .provider(IdpProvider.GENERIC_OIDC).providerConfig(Map.of("issuer", "https://dummy-idp.acme.example",
                        "clientId", "axonia", "clientSecret", "dummy-secret"))
                .ownedAliases(List.of(ALIAS)).build();
    }

    /** Obtains a short-lived master-realm admin token via password grant on admin-cli. */
    private String adminToken() throws Exception {
        var form = "grant_type=password&client_id=admin-cli&username=admin&password=admin";
        var response = http
                .send(HttpRequest.newBuilder(URI.create(kcBase() + "/realms/master/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("admin token endpoint: %s", response.body()).isEqualTo(200);
        return jsonMapper.readTree(response.body()).get("access_token").asString();
    }

    /** GET an Admin-API resource and return the response body as a string. */
    private String adminGet(String adminToken, String path) throws Exception {
        var response = http.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + adminToken).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s: %s", path, response.body()).isEqualTo(200);
        return response.body();
    }

    /** POST an Admin-API resource with a JSON body, tolerating 409 so the call is repeatable across tests. */
    private void adminPost(String adminToken, String path, String json) throws Exception {
        var response = http.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + adminToken).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("POST %s: %s", path, response.body()).isIn(201, 204, 409);
    }

    /** PUT an Admin-API resource with a JSON body. */
    private void adminPut(String adminToken, String path, String json) throws Exception {
        var response = http.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + adminToken).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("PUT %s: %s", path, response.body()).isEqualTo(200);
    }

    private void adminDelete(String adminToken, String path) throws Exception {
        var response = http.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + adminToken).DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("DELETE %s: %s", path, response.body()).isEqualTo(204);
    }

    /** GET an Admin-API resource and return the HTTP status code (no assertion). */
    private int adminGetStatus(String adminToken, String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + adminToken).GET().build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }

    private static String kcBase() {
        return "http://%s:%d".formatted(KEYCLOAK.getHost(), KEYCLOAK.getMappedPort(8080));
    }
}
