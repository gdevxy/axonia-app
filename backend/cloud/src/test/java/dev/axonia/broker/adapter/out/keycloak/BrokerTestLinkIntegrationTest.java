package dev.axonia.broker.adapter.out.keycloak;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.axonia.SharedKeycloak;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The one Keycloak fact the "test a sign-in method" feature rests on: {@code kc_idp_hint} reaches an identity provider
 * that is hidden from the login page and routes no email domain at all.
 *
 * <p>
 * That is what lets an administrator try a connection before a single domain has been verified. Every other way in is
 * closed to an unrouted provider by design - it renders no button, and no address resolves to it - so if the hint did
 * not reach it either, the feature would have to verify a domain first and the whole ordering of the design would
 * invert. It was measured by hand against Keycloak 26.7 and written down nowhere the build could check, which is what
 * this class is for.
 *
 * <p>
 * The control is the same authorization request with the hint taken off. Without it this class would pass just as
 * happily against a realm that redirects everything, and would then be measuring nothing at all.
 *
 * <p>
 * Provisioned through the Admin API rather than by a realm file, because {@code --import-realm} is skip-if-exists: the
 * shared container's realms already exist by the time any test class runs, so an edit to a committed realm file would
 * never reach the running server. The provider is removed again in {@link #leaveTheSharedRealmAsItWasFound} - the realm
 * outlives this class and the rest of the suite shares it.
 *
 * <p>
 * The upstream URLs are pointed at the container's mapped port. The committed realm files pin browser-facing URLs to
 * the fixed compose port 8081 so the same files serve a manual {@code docker compose} stack, and Testcontainers exposes
 * Keycloak on a random one; anything provisioned here has to live in the same world as the request that exercises it.
 * No drive here ever reaches the upstream - both requests stop at the realm's own front door - but a provider pointing
 * at a port nothing answers on is a fixture that would quietly stop meaning what it says.
 */
@Tag("integration")
class BrokerTestLinkIntegrationTest {

    private static final String REALM = "axonia-dev";
    private static final String UPSTREAM_REALM = "customer-acme";
    private static final String SPA_CLIENT = SharedKeycloak.WEB_CLIENT;
    private static final String APP_REDIRECT = "http://localhost:3000/auth/callback";

    /** A connection an administrator has just created: hidden from the login page, and routing nobody. */
    private static final String ALIAS = "test-link-unrouted";

    /**
     * The same connection's second domain, on the alias {@code SsoAliases.forDomain} derives: the base alias, the
     * {@code --} marker, the escaped domain. Its own identity provider, its own {@code /broker/{alias}/endpoint}, and
     * therefore its own reply URL - the one the second domain never had.
     */
    private static final String DERIVED_ALIAS = ALIAS + "--eu-acme-example";

    /**
     * An organization, so the control assertion is about the page production actually serves.
     *
     * <p>
     * Which login template a realm renders depends on realm <em>data</em>, not on configuration: with the organization
     * feature on, a realm holding at least one organization serves the identity-first {@code login-username.ftl}, and
     * an empty realm serves the combined {@code login.ftl}. Other classes in this suite create and delete
     * organizations, so a control that took whatever it was handed would be asserting a different page depending on
     * suite order. This one is created and deleted here to pin it.
     *
     * <p>
     * It is deliberately unrelated to {@link #ALIAS}: the provider under test belongs to no organization and no
     * organization's domain names it as its {@code identityProviderAlias}, which is the whole point of it.
     */
    private static final String CONTROL_ORGANIZATION = "test-link-control";

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static String admin;
    private static String organizationId;

    @BeforeAll
    static void provisionAHiddenProviderThatRoutesNobody() throws Exception {

        admin = adminToken();
        organizationId = createControlOrganization();
        provisionHiddenProvider(ALIAS, "Unrouted test connection");
        provisionHiddenProvider(DERIVED_ALIAS, "Unrouted test connection, second domain");
    }

    /**
     * The measurement the feature rests on: the hint reaches a provider nothing else can reach.
     *
     * <p>
     * A 303 into the realm's own {@code /broker/{alias}/login} endpoint is Keycloak's identity-provider-redirector
     * accepting the hint. It runs before the forms sub-flow, which is why the provider's own invisibility and its lack
     * of a routed domain never get a chance to matter.
     */
    @Test
    void theHintReachesAProviderHiddenFromTheLoginPage() throws Exception {

        var response = authorize("&kc_idp_hint=" + ALIAS);

        assertThat(response.statusCode()).as("the hint did not redirect: %s", summarise(response)).isEqualTo(303);
        assertThat(response.headers().firstValue("Location").orElse(""))
                .as("the hint redirected somewhere other than the provider's broker endpoint")
                .startsWith(SharedKeycloak.baseUrl() + "/realms/" + REALM + "/broker/" + ALIAS + "/login");
    }

    /**
     * The fact every per-domain reply URL rests on. A derived alias is a provider of its own, so the hint carrying it
     * has to land on that provider's own broker endpoint and not on the base alias's - otherwise a "Test sign-in" on a
     * domain row would be testing the first domain again, and the reply URL the row shows would be one nothing
     * consumes.
     */
    @Test
    void theHintReachesADerivedAliasAtItsOwnBrokerEndpoint() throws Exception {

        var response = authorize("&kc_idp_hint=" + DERIVED_ALIAS);

        assertThat(response.statusCode()).as("the hint did not redirect: %s", summarise(response)).isEqualTo(303);
        var location = response.headers().firstValue("Location").orElse("");
        assertThat(location).as("the derived alias was not routed to its own broker endpoint")
                .startsWith(SharedKeycloak.baseUrl() + "/realms/" + REALM + "/broker/" + DERIVED_ALIAS + "/login");
        assertThat(location).as("the derived alias collapsed onto the base alias's endpoint")
                .doesNotStartWith(SharedKeycloak.baseUrl() + "/realms/" + REALM + "/broker/" + ALIAS + "/login");
    }

    /**
     * The control. The identical request with the hint taken off has to stop at the realm's own username form, or the
     * measurement above would be satisfied by a realm that redirects everything.
     *
     * <p>
     * It carries the proof that the provider really is hidden, too, and a stronger one than reading the flag back: the
     * page an administrator would land on offers no way to reach it.
     */
    @Test
    void withoutTheHintTheSameRequestRendersTheUsernameForm() throws Exception {

        var response = authorize("");

        assertThat(response.statusCode()).as("the realm did not render its own login page: %s", summarise(response))
                .isEqualTo(200);
        assertThat(response.body()).as("this is not the identity-first username page")
                .contains("<!-- template: login-username.ftl -->").contains("name=\"username\"");
        assertThat(response.body()).as("the provider is not hidden after all, the login page links straight to it")
                .doesNotContain("/broker/" + ALIAS + "/login");
    }

    /**
     * What the provider is, read back off the running server rather than assumed from what was posted.
     *
     * <p>
     * {@code hideOnLogin} is the Keycloak 26 spelling and lives on the provider itself; older documentation says
     * {@code hideOnLoginPage} and puts it in the config map. A version that ignored the spelling used here would leave
     * the provider visible, and the control above would be the only thing left saying so - so both halves of "hidden,
     * and routing nobody" are pinned here explicitly.
     *
     * <p>
     * Since Keycloak 26.8 an email domain routes to a provider from the Organization's side, through the domain's
     * {@code identityProviderAlias}, and only to a provider linked to that Organization. So "routing nobody" is read
     * from both ends: the provider carries no {@code organizationLinks}, and no Organization in the realm has a domain
     * naming it.
     */
    @Test
    void theProviderIsHiddenAndRoutesNoEmailDomain() throws Exception {

        var provider = JSON.readTree(adminGet("/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS));
        var hidden = provider.get("hideOnLogin");

        assertThat(hidden).as("this Keycloak did not keep a hideOnLogin property at all: %s", provider).isNotNull();
        assertThat(hidden.asBoolean()).as("hideOnLogin did not stick, so this class measures a visible provider")
                .isTrue();
        assertThat(provider.path("organizationLinks").valueStream().toList())
                .as("the provider is linked to an organization, so a domain could route to it").isEmpty();
        assertThat(domainsRoutedTo(ALIAS))
                .as("the provider routes a domain, so the hint is no longer the only way to reach it").isEmpty();
    }

    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() throws Exception {

        adminDelete("/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS);
        adminDelete("/admin/realms/" + REALM + "/identity-provider/instances/" + DERIVED_ALIAS);
        if (organizationId != null) {
            adminDelete("/admin/realms/" + REALM + "/organizations/" + organizationId);
        }
    }

    // -------------------------------------------------------------------------
    // The request under test
    // -------------------------------------------------------------------------

    /**
     * One authorization request as the SPA client makes it, plus whatever the caller appends.
     *
     * <p>
     * The PKCE challenge is not decoration: the client enforces S256, and a request without one is answered with an
     * error redirect rather than with either of the two outcomes this class is trying to tell apart.
     *
     * <p>
     * Redirects are deliberately not followed - {@link HttpClient} does not follow any by default - because the status
     * and the {@code Location} are the measurement.
     */
    private static HttpResponse<String> authorize(String extra) throws Exception {

        var url = SharedKeycloak.issuer(REALM) + "/protocol/openid-connect/auth?client_id=" + SPA_CLIENT
                + "&response_type=code&scope=openid&redirect_uri=" + enc(APP_REDIRECT)
                + "&state=test-link&nonce=test-link&code_challenge=" + s256(randomUrlSafe())
                + "&code_challenge_method=S256" + extra;
        return HTTP.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String summarise(HttpResponse<String> response) {

        var body = response.body().replaceAll("\\s+", " ").trim();
        return "%d -> %s | %s".formatted(response.statusCode(), response.headers().firstValue("Location").orElse("-"),
                body.length() > 300 ? body.substring(0, 300) : body);
    }

    // -------------------------------------------------------------------------
    // Admin API
    // -------------------------------------------------------------------------

    private static void provisionHiddenProvider(String alias, String displayName) throws Exception {

        adminPost("/admin/realms/" + REALM + "/identity-provider/instances", """
                {"alias":"%s","providerId":"oidc","displayName":"%s",
                 "enabled":true,"hideOnLogin":true,
                 "config":{"clientId":"axonia-broker","clientSecret":"broker-secret",
                           "clientAuthMethod":"client_secret_post",
                           "authorizationUrl":"%s/protocol/openid-connect/auth",
                           "tokenUrl":"%s/protocol/openid-connect/token"}}
                """.formatted(alias, displayName, upstream(), upstream()));
    }

    /** Every Organization domain in the realm that names {@code alias} as the provider an address on it is sent to. */
    private static List<String> domainsRoutedTo(String alias) throws Exception {

        var organizations = JSON.readTree(adminGet("/admin/realms/" + REALM + "/organizations?first=0&max=1000"));
        var routed = new ArrayList<String>();
        for (var organization : organizations) {
            JSON.readTree(adminGet("/admin/realms/" + REALM + "/organizations/" + organization.get("id").asString()))
                    .path("domains").valueStream()
                    .filter(domain -> alias.equals(domain.path("identityProviderAlias").asString("")))
                    .forEach(domain -> routed.add(domain.path("name").asString("")));
        }
        return routed;
    }

    private static String createControlOrganization() throws Exception {

        var body = """
                {"name":"%s","alias":"%s","domains":[{"name":"%s.example"}]}""".formatted(CONTROL_ORGANIZATION,
                CONTROL_ORGANIZATION, CONTROL_ORGANIZATION);
        var response = HTTP.send(HttpRequest
                .newBuilder(URI.create(SharedKeycloak.baseUrl() + "/admin/realms/" + REALM + "/organizations"))
                .header("Authorization", "Bearer " + admin).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("create organization: %s", response.body()).isEqualTo(201);
        var location = response.headers().firstValue("Location").orElseThrow();
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private static String adminToken() throws Exception {

        var form = "grant_type=password&client_id=admin-cli&username=admin&password=admin";
        var response = HTTP.send(HttpRequest
                .newBuilder(URI.create(SharedKeycloak.baseUrl() + "/realms/master/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("admin token: %s", response.body()).isEqualTo(200);
        return JSON.readTree(response.body()).get("access_token").asString();
    }

    private static String adminGet(String path) throws Exception {

        var response = HTTP.send(
                HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                        .header("Authorization", "Bearer " + admin).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s: %s", path, response.body()).isEqualTo(200);
        return response.body();
    }

    private static void adminPost(String path, String json) throws Exception {

        var response = HTTP.send(HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                .header("Authorization", "Bearer " + admin).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("POST %s: %s", path, response.body()).isIn(201, 204);
    }

    private static void adminDelete(String path) throws Exception {

        var response = HTTP.send(
                HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                        .header("Authorization", "Bearer " + admin).DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("DELETE %s: %s", path, response.body()).isIn(200, 204, 404);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static String upstream() {

        return SharedKeycloak.issuer(UPSTREAM_REALM);
    }

    private static String randomUrlSafe() {

        var bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String s256(String verifier) throws Exception {

        var digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private static String enc(String value) {

        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
