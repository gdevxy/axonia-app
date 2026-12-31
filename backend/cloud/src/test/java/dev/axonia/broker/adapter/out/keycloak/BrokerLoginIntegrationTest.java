package dev.axonia.broker.adapter.out.keycloak;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.htmlunit.WebClient;
import org.htmlunit.WebRequest;
import org.htmlunit.WebResponse;
import org.htmlunit.WebResponseData;
import org.htmlunit.html.HtmlElement;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlInput;
import org.htmlunit.html.HtmlPage;
import org.htmlunit.util.NameValuePair;
import org.htmlunit.util.WebConnectionWrapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;

import dev.axonia.SharedKeycloak;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionDomainEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionDomainRepository;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionRepository;
import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.application.ConnectionTestTickets.RedeemedTicket;
import dev.axonia.broker.application.ConnectionTestVerdict;
import dev.axonia.broker.application.EntraTenantProof;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spike: proves a real identity-broker login can be driven HEADLESSLY end to end. A member authenticates at an upstream
 * IdP (the {@code customer-acme} realm), Keycloak's {@code axonia-dev} realm brokers the login through
 * first-broker-login, and the app's SPA client receives an authorization code that exchanges into a token carrying the
 * brokered identity.
 *
 * <p>
 * Everything runs against a single live Keycloak (two imported realms) with HtmlUnit as the headless browser - the same
 * driver Keycloak's own testsuite uses. No Chromium, no Playwright, no manual step.
 */
@SpringBootTest
@ActiveProfiles("DEV")
@Tag("integration")
public class BrokerLoginIntegrationTest {

    private static final String OIDC_ALIAS = "customer-acme";
    private static final String SAML_ALIAS = "customer-acme-saml";
    // The port the committed realm files pin their broker URLs to (the fixed compose port); repointed to the random
    // Testcontainers port at startup.
    private static final String COMPOSE_BASE = "http://localhost:8081";
    private static final String APP_REDIRECT = "http://localhost:3000/auth/callback";
    private static final String SPA_CLIENT = "axonia-frontend";

    // Each protocol brokers a distinct upstream user: they both provision into axonia-dev, and sharing an email would
    // trip first-broker-login's "account already exists" linking screen on whichever test runs second.
    private static final String OIDC_USER = "erin@acme.example";
    private static final String SAML_USER = "sam@acme.example";
    private static final String UPSTREAM_PASSWORD = "password";
    private static final String ACME_TENANT = "44444444-4444-4444-4444-444444444444";

    static final GenericContainer<?> KEYCLOAK = SharedKeycloak.container();

    /** Only the credential-less reroute needs the application context; every other drive is raw HTTP. */
    @Autowired
    private IdentityBrokerAdmin brokerAdmin;

    @Autowired
    private SsoConnectionRepository connections;

    @Autowired
    private EntraTenantProof tenantProof;

    @Autowired
    private SsoConnectionDomainRepository routes;

    @Autowired
    private ConnectionTestVerdict verdict;

    @DynamicPropertySource
    static void keycloakProperties(DynamicPropertyRegistry registry) {
        registry.add("axonia.idp.keycloak.base-url", SharedKeycloak::baseUrl);
        registry.add("axonia.idp.keycloak.realm", () -> "axonia-dev");
        registry.add("axonia.idp.keycloak.client-id", () -> "axonia-svc");
        registry.add("axonia.idp.keycloak.client-secret", () -> "s3cr3t");
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> SharedKeycloak.issuer("axonia-dev"));
    }

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String PROVIDERS = "/admin/realms/axonia-dev/identity-provider/instances/";
    private static final String ORGANIZATIONS = "/admin/realms/axonia-dev/organizations";

    private static final Map<String, String> AS_FOUND = new LinkedHashMap<>();
    private static final Set<String> FOUND = new HashSet<>();

    @BeforeAll
    static void repointBrokersToMappedPort() throws Exception {

        // The customer-acme OIDC + SAML brokers, their clients, and the second upstream user all ship in the committed
        // realm files (so the manual compose stack has them too), pinned to the compose port 8081. Testcontainers
        // exposes Keycloak on a random port, so every browser-facing URL that carries 8081 is repointed to it here. The
        // OIDC back-channel token/JWKS URLs stay on the container-internal 8080 and are left untouched.
        var admin = adminToken();
        FOUND.addAll(additions(admin));
        repointClient(admin, "customer-acme", "axonia-broker");
        repointClient(admin, "customer-acme", COMPOSE_BASE + "/realms/axonia-dev");
        repointIdp(admin, OIDC_ALIAS);
        repointIdp(admin, SAML_ALIAS);
    }

    @AfterAll
    static void leaveTheSharedLoginsAsTheyWereFound() throws Exception {

        var admin = adminToken();
        for (var path : additions(admin)) {
            if (!FOUND.contains(path)) {
                adminDelete(admin, path);
            }
        }
        for (var found : AS_FOUND.entrySet()) {
            adminPut(admin, found.getKey(), found.getValue());
        }
    }

    /** Everything a test here can add to the realm beside the providers it changes. */
    private static Set<String> additions(String admin) throws Exception {

        var paths = new HashSet<String>();
        for (var organization : JSON.readTree(adminGet(admin, ORGANIZATIONS + "?max=1000"))) {
            paths.add(ORGANIZATIONS + "/" + organization.get("id").asString());
        }
        for (var alias : List.of(OIDC_ALIAS, SAML_ALIAS)) {
            for (var mapper : JSON.readTree(adminGet(admin, PROVIDERS + alias + "/mappers"))) {
                paths.add(PROVIDERS + alias + "/mappers/" + mapper.get("id").asString());
            }
        }
        return paths;
    }

    @Test
    void oidcBrokerLogin_bringsTheUpstreamIdentityBackAsAToken() throws Exception {

        // given a PKCE challenge for the SPA client, which enforces S256
        var verifier = randomUrlSafe();
        var challenge = s256(verifier);

        // when the member drives the whole OIDC broker login headlessly
        var code = driveBrokerLogin(OIDC_ALIAS, OIDC_USER, challenge);

        // then the authorization code exchanges into a token whose identity is the upstream user's, and the
        // identity-provider mapper stamps which broker vouched for it
        var claims = decodeJwtPayload(exchangeCode(code, verifier).get("id_token").asString());
        assertThat(claims.get("email").asString()).isEqualTo(OIDC_USER);
        assertThat(claims.get("preferred_username").asString()).isEqualTo(OIDC_USER);
        assertThat(claims.get("identity_provider").asString()).isEqualTo(OIDC_ALIAS);
    }

    @Test
    void samlBrokerLogin_bringsTheUpstreamIdentityBackAsAToken() throws Exception {

        // given a PKCE challenge for the SPA client, which enforces S256
        var verifier = randomUrlSafe();
        var challenge = s256(verifier);

        // when the member drives the whole SAML broker login headlessly (HtmlUnit auto-posts the SAML forms)
        var code = driveBrokerLogin(SAML_ALIAS, SAML_USER, challenge);

        // then the authorization code exchanges into a token whose identity is the upstream user's, and the
        // identity-provider mapper stamps which broker vouched for it
        var claims = decodeJwtPayload(exchangeCode(code, verifier).get("id_token").asString());
        assertThat(claims.get("email").asString()).isEqualTo(SAML_USER);
        assertThat(claims.get("identity_provider").asString()).isEqualTo(SAML_ALIAS);
    }

    /**
     * The credential-less broker write, proved on the one thing that could go catastrophically wrong.
     *
     * <p>
     * {@code rerouteConnection} reads an identity provider back and writes it again to change which domain it serves.
     * Keycloak masks {@code clientSecret} on that read, so what actually preserves the secret is Keycloak's own
     * contract of restoring the stored value when the mask is written back - not anything the adapter carries. A unit
     * test stubbing a literal secret asserts a shape Keycloak never produces and would stay green if that contract
     * changed, so the assertion has to be a real OIDC sign-in that still completes afterwards: the back-channel code
     * exchange with the upstream uses the secret, and a wiped one fails it.
     *
     * <p>
     * SAML has no masked key at all, so the other real-Keycloak drives cannot cover this. It is OIDC or nothing.
     */
    @Test
    void anOidcBrokerStillAuthenticatesAfterACredentiallessReroute() throws Exception {

        // given the broker is re-pointed by a write that carries no credential at all. No routes and no organization
        // domains: this asserts what the write preserves, not what it routes, and the routing drives live elsewhere.
        brokerAdmin.rerouteConnection(IdentityBrokerAdmin.BrokerRerouteSpec.builder().organizationId("acme")
                .baseAlias(OIDC_ALIAS).ownedAliases(List.of(OIDC_ALIAS)).protocol(SsoProtocol.OIDC)
                .provider(IdpProvider.GENERIC_OIDC).displayName("Acme Renamed By Reroute").build());

        // when a member signs in through it afterwards
        var verifier = randomUrlSafe();
        var code = driveBrokerLogin(OIDC_ALIAS, OIDC_USER, s256(verifier));

        // then the upstream still accepted the secret Keycloak held, and the identity comes back
        var claims = decodeJwtPayload(exchangeCode(code, verifier).get("id_token").asString());
        assertThat(claims.get("email").asString()).isEqualTo(OIDC_USER);
        assertThat(claims.get("identity_provider").asString()).isEqualTo(OIDC_ALIAS);
    }

    @Test
    void brokeredLoginStaysSignedInAsLongAsAnyOther() throws Exception {

        // given a PKCE challenge for the SPA client, which enforces S256
        var verifier = randomUrlSafe();
        var challenge = s256(verifier);

        // when a member signs in through their own identity provider rather than a password form
        try (var web = new WebClient()) {
            var tokens = exchangeCode(driveBrokerLogin(web, OIDC_ALIAS, OIDC_USER, challenge), verifier);

            // then they are kept signed in exactly as long as anybody else. This is the half that a remember-me
            // checkbox could never cover: only the username+password form reads it, and nobody arriving through an
            // identity provider ever reaches that form, so the whole population of a customer's employees sat on
            // Keycloak's stock thirty minutes while the login page looked perfectly correct.
            assertThat(SessionLifetimeTest.lifetimeOf(tokens.get("refresh_token").asString()))
                    .isGreaterThan(Duration.ofDays(59));

            // and Keycloak's own sign-in outlives a browser restart just as long, which remember-me could never have
            // given a brokered login either, while the upstream realm, which the option does not name, keeps the
            // browser-session cookie Keycloak gives it
            assertThat(SessionLifetimeTest.identityCookieLifetime(web, "axonia-dev"))
                    .isGreaterThan(Duration.ofDays(364));
            assertThat(SessionLifetimeTest.identityCookieLifetime(web, "customer-acme")).isZero();
        }
    }

    /**
     * The whole SAML proof chain on a real Keycloak: Entra's {@code tenantid} assertion attribute, the SAML importer
     * axonia provisions, the {@code entra_tid} user attribute, the client protocol mapper that emits it, and the proof
     * that stamps the row. Every other test of it restates one link from one side of a boundary; this is the only place
     * the links are checked against each other.
     *
     * <p>
     * The importer is installed here through the same Admin API call provisioning makes, rather than by upserting the
     * connection through {@code IdentityBrokerAdmin}: an upsert would replace the dev broker's whole configuration,
     * switching signature validation on against an upstream that signs nothing. For the same reason the trust root is
     * asserted by the seeded row alone - the dev broker is not on a descriptor URL - and the proof call is made
     * directly rather than reached through the just-in-time provisioning path.
     */
    @Test
    void samlBrokerLogin_carriesEntrasTenantIdThroughToTheProof() throws Exception {

        var admin = adminToken();
        installEntraTidImporter(admin, SAML_ALIAS);
        var row = connections.save(
                SsoConnectionEntity.builder().organizationId("default").protocol("SAML").displayName("Acme Entra SAML")
                        .status("ENABLED").emailDomains("acme.example").keycloakIdpAlias(SAML_ALIAS).provider("ENTRA")
                        .aadTenantId(ACME_TENANT).samlTrustRoot(SamlTrustRoot.DESCRIPTOR_URL.name()).build());
        assertThat(row.getTenantProvedAt()).as("the seeded row starts unproved").isNull();
        try {
            var verifier = randomUrlSafe();
            var code = driveBrokerLogin(SAML_ALIAS, SAML_USER, s256(verifier));
            var claims = decodeJwtPayload(exchangeCode(code, verifier).get("access_token").asString());

            assertThat(claims.path("entra_tid").asString()).as("entra_tid on %s", claims).isEqualTo(ACME_TENANT);
            assertThat(claims.path("identity_provider").asString()).as("identity_provider on %s", claims)
                    .isEqualTo(SAML_ALIAS);

            tenantProof.recordProofFromSignIn("default", claims.path("identity_provider").asString(),
                    claims.path("entra_tid").asString());

            assertThat(connections.findById(row.getId()).orElseThrow().getTenantProvedAt()).isNotNull();
        } finally {
            connections.deleteById(row.getId());
        }
    }

    /**
     * The one check no unit test can make: the route comparison against a token the realm really signed, decoded by the
     * application's own {@code JwtDecoder} over the container's JWKS. The seeded connection owns the dev broker's alias
     * as its base alias and a derived route beside it; the sign-in goes through the base alias, and the same token is
     * spent on both tickets. On the derived route's ticket it is {@code NOT_THIS_ROUTE}, stamped on the route row and
     * nowhere else; on the base alias's ticket it passes, stamped on the connection.
     *
     * <p>
     * A generic OIDC provider rather than Entra, so no tenant proof is expected and the route check is the only thing
     * between this token and a pass. The rows are committed (this class is not transactional) and removed in
     * {@code finally}, as the SAML proof drive above does with its own.
     */
    @Test
    void aRealSignInThroughOneAliasIsNotThisRouteForASiblingAlias() throws Exception {

        var derivedAlias = OIDC_ALIAS + "--eu-acme-example";
        var connection = connections.save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC")
                .displayName("Acme OIDC").status("ENABLED").emailDomains("acme.example,eu.acme.example")
                .keycloakIdpAlias(OIDC_ALIAS).provider("GENERIC_OIDC").build());
        var route = routes.save(SsoConnectionDomainEntity.builder().ssoConnectionId(connection.getId())
                .organizationId("default").domain("eu.acme.example").keycloakIdpAlias(derivedAlias).build());
        try {
            var verifier = randomUrlSafe();
            var code = driveBrokerLogin(OIDC_ALIAS, OIDC_USER, s256(verifier));
            var accessToken = exchangeCode(code, verifier).get("access_token").asString();
            var claims = decodeJwtPayload(accessToken);
            assertThat(claims.path("identity_provider").asString()).isEqualTo(OIDC_ALIAS);
            assertThat(claims.path("iss").asString())
                    .as("the decoder validates iss against the mapped-port issuer; a compose-port iss is the "
                            + "Testcontainers port-duality trap and would read as TOKEN_NOT_VERIFIED")
                    .isEqualTo(issuer("axonia-dev"));
            assertThat(claims.path("org").asString())
                    .as("a foreign org claim would be NOT_THIS_CONNECTION, which is not what this drive measures")
                    .isIn("", "default");

            verdict.record(new RedeemedTicket("default", connection.getId(), derivedAlias), accessToken, null);

            var stamped = routes.findById(route.getId()).orElseThrow();
            assertThat(stamped.getLastTestOutcome()).isEqualTo(ConnectionTestOutcome.FAILED.name());
            assertThat(stamped.getLastTestDetail()).isEqualTo(ConnectionTestFailure.NOT_THIS_ROUTE.name());
            assertThat(connections.findById(connection.getId()).orElseThrow().getLastTestOutcome())
                    .as("the connection's own proof is not the route's").isNull();

            verdict.record(new RedeemedTicket("default", connection.getId(), OIDC_ALIAS), accessToken, null);

            assertThat(connections.findById(connection.getId()).orElseThrow().getLastTestOutcome())
                    .isEqualTo(ConnectionTestOutcome.PASSED.name());
        } finally {
            routes.deleteById(route.getId());
            connections.deleteById(connection.getId());
        }
    }

    private static void installEntraTidImporter(String admin, String alias) throws Exception {

        var body = """
                {"name":"entra-tid-importer","identityProviderAlias":"%s",
                 "identityProviderMapper":"saml-user-attribute-idp-mapper",
                 "config":{"syncMode":"FORCE","user.attribute":"entra_tid",
                           "attribute.name":"http://schemas.microsoft.com/identity/claims/tenantid"}}
                """.formatted(alias);
        var response = HTTP.send(HttpRequest
                .newBuilder(URI.create(
                        kcBase() + "/admin/realms/axonia-dev/identity-provider/instances/" + alias + "/mappers"))
                .header("Authorization", "Bearer " + admin).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("mapper: %s", response.body()).isIn(201, 409);
    }

    // -------------------------------------------------------------------------
    // Headless browser driver
    // -------------------------------------------------------------------------

    private String driveBrokerLogin(String idpAlias, String username, String challenge) throws IOException {

        try (var web = new WebClient()) {
            return driveBrokerLogin(web, idpAlias, username, challenge);
        }
    }

    private String driveBrokerLogin(WebClient web, String idpAlias, String username, String challenge)
            throws IOException {

        web.getOptions().setThrowExceptionOnScriptError(false);
        web.getOptions().setThrowExceptionOnFailingStatusCode(false);
        web.getOptions().setCssEnabled(false);

        // The SPA callback host is not served in the test; intercept it to capture the authorization code.
        var captured = new String[1];
        web.setWebConnection(new WebConnectionWrapper(web) {
            @Override
            public WebResponse getResponse(WebRequest request) throws IOException {
                var url = request.getUrl();
                if ("localhost".equals(url.getHost()) && url.getPort() == 3000) {
                    captured[0] = url.getQuery();
                    return new WebResponse(new WebResponseData("captured".getBytes(StandardCharsets.UTF_8), 200, "OK",
                            List.of(new NameValuePair("Content-Type", "text/html"))), request, 0);
                }
                return super.getResponse(request);
            }
        });

        // kc_idp_hint jumps straight to the upstream IdP, skipping the axonia-dev IdP-selection screen.
        var authUrl = issuer("axonia-dev") + "/protocol/openid-connect/auth?client_id=" + SPA_CLIENT
                + "&response_type=code&scope=openid&redirect_uri=" + enc(APP_REDIRECT) + "&state=spike&nonce=spike"
                + "&code_challenge=" + challenge + "&code_challenge_method=S256&kc_idp_hint=" + idpAlias;

        HtmlPage loginPage = web.getPage(authUrl);
        HtmlForm loginForm = loginPage.getFirstByXPath("//form[@id='kc-form-login']");
        ((HtmlInput) loginForm.getInputByName("username")).setValue(username);
        ((HtmlInput) loginForm.getInputByName("password")).setValue(UPSTREAM_PASSWORD);
        HtmlElement loginSubmit = loginForm.getFirstByXPath(".//*[@type='submit']");
        HtmlPage current = (HtmlPage) loginSubmit.click();

        // A fresh brokered user may hit the first-broker-login Review Profile page; submit it if shown.
        if (captured[0] == null) {
            current = submitReviewProfileIfPresent(current);
        }

        assertThat(captured[0]).as("SPA callback not reached.\nPAGE: %s\nKEYCLOAK: %s",
                current.asNormalizedText().replaceAll("\\s+", " ").trim(), keycloakErrors()).isNotNull();
        return param(captured[0], "code");
    }

    private HtmlPage submitReviewProfileIfPresent(HtmlPage page) throws IOException {

        HtmlForm form = page.getFirstByXPath("//form[@id='kc-update-profile-form']");
        if (form == null) {
            return page;
        }
        // Fill only the name fields the upstream did not supply; the email is prefilled from the brokered identity and
        // must not be overwritten, or the two protocols would collide on the same account again.
        setIfPresent(form, "firstName", "Broker");
        setIfPresent(form, "lastName", "Tester");
        HtmlElement submit = form.getFirstByXPath(".//*[@type='submit']");
        return (HtmlPage) submit.click();
    }

    private static String keycloakErrors() {

        return KEYCLOAK.getLogs().lines().filter(line -> line.contains("ERROR") || line.contains("Exception"))
                .reduce("", (all, line) -> all + "\n" + line);
    }

    private void setIfPresent(HtmlForm form, String name, String value) {

        var inputs = form.getInputsByName(name);
        if (!inputs.isEmpty()) {
            inputs.get(0).setValue(value);
        }
    }

    // -------------------------------------------------------------------------
    // Repoint the committed 8081 fixtures to the container's random mapped port
    // -------------------------------------------------------------------------

    private static void repointIdp(String admin, String alias) throws Exception {

        repointPath(admin, PROVIDERS + alias);
    }

    private static void repointClient(String admin, String realm, String clientId) throws Exception {

        var found = JSON.readTree(adminGet(admin, "/admin/realms/" + realm + "/clients?clientId=" + enc(clientId)));
        repointPath(admin, "/admin/realms/" + realm + "/clients/" + found.get(0).get("id").asString());
    }

    private static void repointPath(String admin, String path) throws Exception {

        var found = adminGet(admin, path);
        AS_FOUND.put(path, found);
        adminPut(admin, path, repoint(found));
    }

    /**
     * Rewrites every browser-facing compose URL (host:8081) in a Keycloak representation to the container's mapped
     * port. The OIDC back-channel URLs use the container-internal 8080 and are deliberately left alone.
     */
    private static String repoint(String representation) {

        return representation.replace("localhost:8081", KEYCLOAK.getHost() + ":" + KEYCLOAK.getMappedPort(8080));
    }

    private static void adminDelete(String admin, String path) throws Exception {

        var response = HTTP.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + admin).DELETE().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("DELETE %s: %s", path, response.body()).isEqualTo(204);
    }

    private static void adminPut(String admin, String path, String json) throws Exception {

        var response = HTTP.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + admin).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("PUT %s: %s", path, response.body()).isIn(200, 204);
    }

    // -------------------------------------------------------------------------
    // Token + JWT
    // -------------------------------------------------------------------------

    /** The whole token response: the id token carries the identity, the refresh token carries the lifetime. */
    private tools.jackson.databind.JsonNode exchangeCode(String code, String verifier) throws Exception {

        var form = "grant_type=authorization_code&client_id=" + SPA_CLIENT + "&client_secret="
                + SharedKeycloak.WEB_CLIENT_SECRET + "&code=" + code + "&redirect_uri=" + enc(APP_REDIRECT)
                + "&code_verifier=" + verifier;
        var response = HTTP
                .send(HttpRequest.newBuilder(URI.create(issuer("axonia-dev") + "/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("token exchange: %s", response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static tools.jackson.databind.JsonNode decodeJwtPayload(String jwt) {

        var payload = new String(java.util.Base64.getUrlDecoder().decode(jwt.split("\\.")[1]), StandardCharsets.UTF_8);
        return JSON.readTree(payload);
    }

    // -------------------------------------------------------------------------
    // Admin token + helpers
    // -------------------------------------------------------------------------

    private static String adminToken() throws Exception {

        var form = "grant_type=password&client_id=admin-cli&username=admin&password=admin";
        var response = HTTP
                .send(HttpRequest.newBuilder(URI.create(kcBase() + "/realms/master/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("admin token: %s", response.body()).isEqualTo(200);
        return JSON.readTree(response.body()).get("access_token").asString();
    }

    private static String adminGet(String admin, String path) throws Exception {

        var response = HTTP.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + admin).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s: %s", path, response.body()).isEqualTo(200);
        return response.body();
    }

    private static String randomUrlSafe() {

        var bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String s256(String verifier) throws Exception {

        var digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private static String param(String query, String key) {

        for (var pair : query.split("&")) {
            var kv = pair.split("=", 2);
            if (kv[0].equals(key)) {
                return kv[1];
            }
        }
        throw new IllegalStateException("no %s in %s".formatted(key, query));
    }

    private static String enc(String value) {

        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String issuer(String realm) {

        return kcBase() + "/realms/" + realm;
    }

    private static String kcBase() {

        return "http://%s:%d".formatted(KEYCLOAK.getHost(), KEYCLOAK.getMappedPort(8080));
    }
}
