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
import java.time.Instant;
import java.util.Base64;
import java.util.List;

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
import org.testcontainers.containers.GenericContainer;

import dev.axonia.SharedKeycloak;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Staying signed in is a property of the session a login creates, and the app reads it through exactly one thing: the
 * refresh token it stores, which Keycloak stamps with the session's idle timeout. While that token is alive the app
 * renews in place and the member never sees a login form; the moment it dies they are sent back to Keycloak.
 *
 * <p>
 * So this signs in against a real Keycloak and reads the lifetime off the token the browser would actually keep. The
 * realm fields behind it are pinned by {@code RealmSessionPolicyTest}, and neither test can stand in for the other: a
 * realm can declare sixty days and still hand out a thirty-minute token, which is precisely what happened while the
 * lifetime hung on a remember-me checkbox that only one authenticator in the whole flow ever read.
 *
 * <p>
 * The realm is given an organization first, because that decides which forms a member walks through: with one Keycloak
 * takes the identity-first path and asks for the username and the password on separate pages, without one it asks for
 * both at once. Production has customers, so production is on the identity-first path. The organization is removed
 * again afterwards so the rest of the suite sees the realm it did before.
 *
 * @see dev.axonia.broker.adapter.out.keycloak.RealmSessionPolicyTest
 * @see BrokerLoginIntegrationTest
 */
@Tag("integration")
public class SessionLifetimeTest {

    private static final String REALM = "axonia-dev";
    private static final String SPA_CLIENT = "axonia-frontend";
    private static final String APP_REDIRECT = "http://localhost:3000/auth/callback";

    private static final String MEMBER = "alice";
    private static final String MEMBER_PASSWORD = "password";
    /** Nothing joins it and its domain matches no member's email, so it steers the flow and nothing else. */
    private static final String ORGANIZATION = "session-lifetime-probe";

    /**
     * A day short of the sixty the realms declare, because the token is stamped when the login completes rather than
     * when this test started. Anything near it proves the point; the failure this guards against is a token good for
     * thirty minutes.
     */
    private static final Duration STAYS_SIGNED_IN = Duration.ofDays(59);

    /**
     * The realms' 365-day session ceiling, less a day for the same reason as {@link #STAYS_SIGNED_IN}. The failure this
     * guards against is a cookie with no expiry at all, which the browser deletes on quit.
     */
    private static final Duration KEYCLOAK_REMEMBERS = Duration.ofDays(364);

    static final GenericContainer<?> KEYCLOAK = SharedKeycloak.container();

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static String organizationId;

    @BeforeAll
    static void takeTheIdentityFirstPath() throws Exception {

        organizationId = createOrganization();
    }

    @AfterAll
    static void leaveTheRealmAsItWasFound() throws Exception {

        deleteOrganization(organizationId);
    }

    @Test
    void handsTheAppARefreshTokenGoodForTheWholeSignedInWindow() throws Exception {

        // given a PKCE challenge for the SPA client, which enforces S256
        var verifier = randomUrlSafe();

        // when a member signs in the way the app signs them in
        var tokens = exchangeCode(signIn(s256(verifier)), verifier);

        // then the token the browser keeps outlives the visit by two months, so coming back tomorrow, or in a month,
        // renews in place instead of landing on a login form
        assertThat(lifetimeOf(tokens.get("refresh_token").asString())).isGreaterThan(STAYS_SIGNED_IN);
    }

    @Test
    void keepsKeycloaksOwnSignInAcrossABrowserRestart() throws Exception {

        try (var web = browser()) {

            // when a member signs in the way the app signs them in
            signIn(web, s256(randomUrlSafe()));

            // then Keycloak's sign-in cookie outlives the browser as the app's session does. Left a browser-session
            // cookie, a restart keeps the member signed in to axonia but not to Keycloak, and entering another
            // organization, which has to pass back through Keycloak, lands on a login form.
            assertThat(identityCookieLifetime(web, REALM)).isGreaterThan(KEYCLOAK_REMEMBERS);
        }
    }

    /**
     * How long the browser keeps a realm's Keycloak sign-in cookie; zero for a cookie it deletes on quit. Every realm
     * sets its own under its own path on the same host, so a brokered login holds the upstream realm's too.
     */
    public static Duration identityCookieLifetime(WebClient web, String realm) {

        var cookie = web.getCookieManager().getCookies().stream()
                .filter(candidate -> "KEYCLOAK_IDENTITY".equals(candidate.getName()))
                .filter(candidate -> candidate.getPath().startsWith("/realms/" + realm + "/")).findFirst()
                .orElseThrow(() -> new AssertionError("Keycloak set no KEYCLOAK_IDENTITY cookie for " + realm));
        return cookie.getExpires() == null
                ? Duration.ZERO
                : Duration.between(Instant.now(), cookie.getExpires().toInstant());
    }

    /** How long the token has left, read from its own {@code exp}. */
    public static Duration lifetimeOf(String jwt) {

        var payload = new String(Base64.getUrlDecoder().decode(jwt.split("\\.")[1]), StandardCharsets.UTF_8);
        return Duration.between(Instant.now(), Instant.ofEpochSecond(JSON.readTree(payload).get("exp").asLong()));
    }

    private static String signIn(String challenge) throws IOException {

        try (var web = browser()) {
            return signIn(web, challenge);
        }
    }

    /** Drives the realm's login flow to completion and returns the authorization code it comes back with. */
    private static String signIn(WebClient web, String challenge) throws IOException {

        // The SPA callback host is not served in the test; intercept it to capture the query Keycloak sends back.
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

        // The identity-first path asks for the username on its own page and the password on the next one. Fill
        // whatever the page in hand carries and submit it, until the callback is reached.
        HtmlPage page = web.getPage(authorizationUrl(challenge));
        for (var step = 0; captured[0] == null && step < 3; step++) {
            page = submit(fill(loginForm(page)));
        }

        assertThat(captured[0]).as("the login never reached the SPA callback; last page:%n%s", page.asNormalizedText())
                .isNotNull();
        return param(captured[0], "code");
    }

    private static HtmlForm fill(HtmlForm form) {

        setIfPresent(form, "username", MEMBER);
        setIfPresent(form, "password", MEMBER_PASSWORD);
        return form;
    }

    private static void setIfPresent(HtmlForm form, String name, String value) {

        var inputs = form.getInputsByName(name);
        if (!inputs.isEmpty()) {
            ((HtmlInput) inputs.get(0)).setValue(value);
        }
    }

    private static HtmlPage submit(HtmlForm form) throws IOException {

        HtmlElement submit = form.getFirstByXPath(".//*[@type='submit']");
        return (HtmlPage) submit.click();
    }

    private static HtmlForm loginForm(HtmlPage page) {

        HtmlForm form = page.getFirstByXPath("//form[@id='kc-form-login']");
        assertThat(form).as("no login form on the rendered page:%n%s", page.asNormalizedText()).isNotNull();
        return form;
    }

    private static WebClient browser() {

        var web = new WebClient();
        web.getOptions().setThrowExceptionOnScriptError(false);
        web.getOptions().setThrowExceptionOnFailingStatusCode(false);
        web.getOptions().setCssEnabled(false);
        return web;
    }

    private static tools.jackson.databind.JsonNode exchangeCode(String code, String verifier) throws Exception {

        var form = "grant_type=authorization_code&client_id=" + SPA_CLIENT + "&client_secret="
                + SharedKeycloak.WEB_CLIENT_SECRET + "&code=" + code + "&redirect_uri=" + enc(APP_REDIRECT)
                + "&code_verifier=" + verifier;
        var response = HTTP.send(
                HttpRequest.newBuilder(URI.create(SharedKeycloak.issuer(REALM) + "/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("token exchange: %s", response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static String authorizationUrl(String challenge) {

        return SharedKeycloak.issuer(REALM) + "/protocol/openid-connect/auth?client_id=" + SPA_CLIENT
                + "&response_type=code&scope=openid&redirect_uri=" + enc(APP_REDIRECT)
                + "&state=lifetime&nonce=lifetime&code_challenge=" + challenge + "&code_challenge_method=S256";
    }

    private static String randomUrlSafe() {

        var bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String s256(String verifier) throws IOException {

        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception e) {
            throw new IOException("cannot build a PKCE challenge", e);
        }
    }

    private static String param(String query, String name) {

        for (var pair : query.split("&")) {
            var split = pair.split("=", 2);
            if (name.equals(split[0])) {
                return split.length == 2 ? split[1] : "";
            }
        }
        throw new AssertionError("no " + name + " in the callback query: " + query);
    }

    private static String createOrganization() throws Exception {

        var body = """
                {"name":"%s","alias":"%s","domains":[{"name":"%s.example"}]}""".formatted(ORGANIZATION, ORGANIZATION,
                ORGANIZATION);
        var response = HTTP.send(HttpRequest
                .newBuilder(URI.create(SharedKeycloak.baseUrl() + "/admin/realms/" + REALM + "/organizations"))
                .header("Authorization", "Bearer " + adminToken()).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("create organization: %s", response.body()).isEqualTo(201);
        var location = response.headers().firstValue("Location").orElseThrow();
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private static void deleteOrganization(String id) throws Exception {

        var response = HTTP.send(
                HttpRequest
                        .newBuilder(URI
                                .create(SharedKeycloak.baseUrl() + "/admin/realms/" + REALM + "/organizations/" + id))
                        .header("Authorization", "Bearer " + adminToken()).DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("delete organization %s: %s", id, response.body()).isIn(200, 204);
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

    private static String enc(String value) {

        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
