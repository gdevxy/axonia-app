package dev.axonia.broker.adapter.out.keycloak;

import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.htmlunit.HttpMethod;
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

import dev.axonia.SharedKeycloak;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** One person's browser: every sign-in in it shares Keycloak's cookies, and a new one starts signed out. */
final class KeycloakBrowser implements AutoCloseable {

    private static final String APP = "http://localhost:3000/auth/callback";
    private static final String VERIFIER = "a-verifier-long-enough-for-the-forty-three-character-minimum";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final WebClient web = new WebClient();
    private String landedOn;

    KeycloakBrowser() {

        web.getOptions().setThrowExceptionOnScriptError(false);
        web.getOptions().setThrowExceptionOnFailingStatusCode(false);
        web.getOptions().setCssEnabled(false);
        web.setWebConnection(new WebConnectionWrapper(web) {
            @Override
            public WebResponse getResponse(WebRequest request) throws IOException {
                if (isARedirectBack(request.getUrl())) {
                    landedOn = request.getUrl().getQuery();
                    return new WebResponse(new WebResponseData("landed".getBytes(StandardCharsets.UTF_8), 200, "OK",
                            List.of(new NameValuePair("Content-Type", "text/html"))), request, 0);
                }
                if (GitHubStub.HOST.equals(request.getUrl().getHost())) {
                    request.setUrl(new URL(request.getUrl().toString().replace(GitHubStub.HOST, "localhost")));
                }
                return super.getResponse(request);
            }
        });
    }

    private static boolean isARedirectBack(URL url) {

        var query = url.getQuery();
        return query != null && query.contains("code=")
                && (url.getPort() == 3000 || url.getPath().endsWith("/" + KeycloakRealm.BROKERED + "/account/"));
    }

    /** The access token of a sign-in that went straight through, with no page in the way after the provider's own. */
    JsonNode signIn(String alias, String username) {

        var page = arrive(alias, username);
        assertThat(landedOn).as("%s stopped at: %s%nKEYCLOAK: %s", alias, page.asNormalizedText(), lastErrors())
                .isNotNull();
        return token();
    }

    /** The access token of whoever consents at the stubbed GitHub, where no page asks who they are. */
    JsonNode signInAtGitHub(String alias) {

        var page = open(SharedKeycloak.WEB_CLIENT, APP, "&kc_idp_hint=" + alias);
        assertThat(landedOn).as("%s stopped at: %s%nKEYCLOAK: %s", alias, page.asNormalizedText(), lastErrors())
                .isNotNull();
        return token();
    }

    /** The raw token of the person signed in, once they enter an Organization they belong to. */
    String enter(String organization) {

        open(SharedKeycloak.WEB_CLIENT, APP,
                "&scope=" + KeycloakRealm.encode("openid profile email organization:" + organization));
        assertThat(landedOn).as("nobody entered %s", organization).isNotNull();
        return exchange(SharedKeycloak.WEB_CLIENT, APP).get("access_token").asString();
    }

    /** The access token of whoever just landed back in the app. */
    JsonNode token() {

        assertThat(landedOn).as("nobody landed").isNotNull();
        return claims(exchange(SharedKeycloak.WEB_CLIENT, APP).get("access_token").asString());
    }

    /** Signs in at the provider and answers whatever page Keycloak shows next. */
    HtmlPage arrive(String alias, String username) {
        return signInAtTheProvider(open(SharedKeycloak.WEB_CLIENT, APP, "&kc_idp_hint=" + alias), alias, username);
    }

    /** Signs in with a username and a password, asked for on one page or on two, and answers the page after. */
    HtmlPage arriveWithPassword(String username) {

        var page = open(SharedKeycloak.WEB_CLIENT, APP, "");
        for (var step = 0; step < 2 && landedOn == null; step++) {
            HtmlForm form = page.getFirstByXPath("//form[@id='kc-form-login']");
            form.getInputsByName("username").forEach(input -> input.setValue(username));
            form.getInputsByName("password").forEach(input -> input.setValue(KeycloakRealm.PASSWORD));
            page = click(form);
        }
        return page;
    }

    /** Answers Keycloak's question whether the existing account is one's own, by signing in to it. */
    HtmlPage confirmWithPassword(HtmlPage asked) {

        var instead = pressed(pressed(asked, "//button[@value='linkAccount']"), "//*[@id='try-another-way']");
        var page = pressed(instead, "//*[@role='button'][contains(., 'Password')]");
        HtmlForm form = page.getFirstByXPath("//form[@id='kc-form-login']");
        assertThat(form).as("no password asked for: %s", page.asNormalizedText()).isNotNull();
        ((HtmlInput) form.getInputByName("password")).setValue(KeycloakRealm.PASSWORD);
        return click(form);
    }

    private static HtmlPage pressed(HtmlPage page, String xpath) {

        HtmlElement element = page.getFirstByXPath(xpath);
        assertThat(element).as("no %s on: %s", xpath, page.asXml()).isNotNull();
        try {
            return element.click();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HtmlPage click(HtmlForm form) {

        try {
            return ((HtmlElement) form.getFirstByXPath(".//*[@type='submit']")).click();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean asksForASignInAtTheProvider(HtmlPage page) {
        return page.getUrl().getPath().contains("/realms/" + KeycloakRealm.UPSTREAM + "/");
    }

    HtmlPage signInAtTheProvider(HtmlPage page, String alias, String username) {

        HtmlForm form = page.getFirstByXPath("//form[@id='kc-form-login']");
        assertThat(form).as("no sign-in form for %s: %s", alias, page.asNormalizedText()).isNotNull();
        ((HtmlInput) form.getInputByName("username")).setValue(username);
        ((HtmlInput) form.getInputByName("password")).setValue(KeycloakRealm.PASSWORD);
        return click(form);
    }

    /** Forgets the provider's own session, so that somebody else can sign in there from the same browser. */
    void signOutAtTheProvider() {

        web.getCookieManager().getCookies().stream()
                .filter(cookie -> cookie.getPath().contains("/realms/" + KeycloakRealm.UPSTREAM))
                .forEach(web.getCookieManager()::removeCookie);
    }

    boolean landed() {
        return landedOn != null;
    }

    /** The page an application-initiated action shows somebody already signed in, or the landing page without one. */
    HtmlPage startAction(String action) {
        return open(SharedKeycloak.WEB_CLIENT, APP, "&kc_action=" + action);
    }

    /** Signs in through one provider while the same address asks for the action. */
    HtmlPage arriveAskingForAction(String alias, String username, String action) {

        return signInAtTheProvider(
                open(SharedKeycloak.WEB_CLIENT, APP, "&kc_idp_hint=" + alias + "&kc_action=" + action), alias,
                username);
    }

    /** The status Keycloak answers somebody signed in who asks its older linking address for a provider. */
    int askTheBrokerToLink(String alias) {

        try {
            return web.getPage(SharedKeycloak.issuer(KeycloakRealm.BROKERED) + "/broker/" + alias + "/link?client_id="
                    + SharedKeycloak.WEB_CLIENT + "&redirect_uri=" + KeycloakRealm.encode(APP) + "&nonce=a-nonce&hash="
                    + challenge()).getWebResponse().getStatusCode();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Posts the page's own form with the given fields, whether or not the page offers them. */
    HtmlPage submit(HtmlPage page, Map<String, String> fields) {

        HtmlForm form = page.getFirstByXPath("//form[translate(@method, 'POST', 'post')='post']");
        assertThat(form).as("nothing to submit on: %s", page.asNormalizedText()).isNotNull();
        try {
            var request = new WebRequest(page.getFullyQualifiedUrl(form.getActionAttribute()), HttpMethod.POST);
            var parameters = new ArrayList<NameValuePair>();
            fields.forEach((name, value) -> parameters.add(new NameValuePair(name, value)));
            request.setRequestParameters(parameters);
            return web.getPage(request);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What the account console sends when somebody saves their personal info. */
    int saveInAccountConsole(String token, Map<String, String> fields) {

        return send(accountApi(token, "").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(fields)))).statusCode();
    }

    /** The status and body of the account API's answer to somebody asking to link a provider themselves. */
    HttpResponse<String> askTheAccountApiToLink(String alias) {

        return send(
                accountApi(openAccountConsole(),
                        "linked-accounts/" + alias + "?redirectUri="
                                + KeycloakRealm.encode(SharedKeycloak.issuer(KeycloakRealm.BROKERED) + "/account/"))
                        .GET());
    }

    /** The token the account console works with. */
    String openAccountConsole() {

        var account = SharedKeycloak.issuer(KeycloakRealm.BROKERED) + "/account/";
        var page = open("account-console", account, "");
        assertThat(landedOn).as("the account console stopped at: %s", page.asNormalizedText()).isNotNull();
        return exchange("account-console", account).get("access_token").asString();
    }

    private static HttpRequest.Builder accountApi(String token, String path) {

        return HttpRequest.newBuilder(URI.create(SharedKeycloak.issuer(KeycloakRealm.BROKERED) + "/account/" + path))
                .header("Authorization", "Bearer " + token).header("Accept", "application/json");
    }

    @Override
    public void close() {
        web.close();
    }

    private HtmlPage open(String client, String redirect, String extra) {

        landedOn = null;
        try {
            return web.getPage(SharedKeycloak.issuer(KeycloakRealm.BROKERED)
                    + "/protocol/openid-connect/auth?response_type=code&client_id=" + client + "&redirect_uri="
                    + KeycloakRealm.encode(redirect) + "&state=drive&nonce=" + UUID.randomUUID()
                    + "&code_challenge_method=S256&code_challenge=" + challenge() + extra
                    + (extra.contains("scope=") ? "" : "&scope=openid"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode exchange(String client, String redirect) {

        var code = Arrays.stream(landedOn.split("&")).filter(pair -> pair.startsWith("code=")).findFirst().orElseThrow()
                .substring("code=".length());
        var secret = client.equals(SharedKeycloak.WEB_CLIENT)
                ? "&client_secret=" + SharedKeycloak.WEB_CLIENT_SECRET
                : "";
        var response = send(HttpRequest
                .newBuilder(
                        URI.create(SharedKeycloak.issuer(KeycloakRealm.BROKERED) + "/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers
                        .ofString("grant_type=authorization_code&client_id=" + client + secret + "&code=" + code
                                + "&redirect_uri=" + KeycloakRealm.encode(redirect) + "&code_verifier=" + VERIFIER)));
        assertThat(response.statusCode()).as("token exchange: %s", response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) {

        try {
            return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static String lastErrors() {

        var errors = SharedKeycloak.container().getLogs().lines()
                .filter(line -> line.contains("ERROR") || line.contains("Caused by")).toList();
        return String.join("\n", errors.subList(Math.max(0, errors.size() - 5), errors.size()));
    }

    private static JsonNode claims(String token) {
        return JSON.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
    }

    private static String challenge() {

        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
