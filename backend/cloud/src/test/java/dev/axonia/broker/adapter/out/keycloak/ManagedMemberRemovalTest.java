package dev.axonia.broker.adapter.out.keycloak;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import dev.axonia.SharedKeycloak;
import dev.axonia.broker.application.OrganizationRouting;
import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.shared.api.error.ConflictException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A person who arrived through a company login is a managed member, and Keycloak deletes the whole account of a managed
 * member it removes. Every drive is a real brokered sign-in, and every removal runs as the narrowed service account.
 */
@Tag("integration")
class ManagedMemberRemovalTest {

    private static final String PLATFORM = "axonia-dev";
    private static final String UPSTREAM = "customer-acme";
    private static final String COMPANY = "departure-company";
    private static final String PROVIDER = "departure-login";
    private static final String DOMAIN = "departure.example";
    private static final String UPSTREAM_CLIENT = "departure-broker";
    private static final String UPSTREAM_SECRET = "departure-secret";
    private static final String APP_REDIRECT = "http://localhost:3000/auth/callback";
    private static final String VERIFIER = "departure-verifier-departure-verifier-departure-verifier";

    private static final KeycloakGroupsProperties PROPS = new KeycloakGroupsProperties(SharedKeycloak.baseUrl(),
            PLATFORM, "axonia-svc", "s3cr3t");
    private static final RestClient SERVICE_ACCOUNT = KeycloakAdminClients
            .on(RestClient.builder().baseUrl(SharedKeycloak.baseUrl()), PROPS);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<String> CREATED = new ArrayList<>();

    private static String companyId;

    private final KeycloakHubOrganizationsAdapter sut = new KeycloakHubOrganizationsAdapter(SERVICE_ACCOUNT, PROPS);

    @BeforeAll
    static void connectACompanyLogin() {

        create("/admin/realms/" + UPSTREAM + "/clients",
                Map.of("clientId", UPSTREAM_CLIENT, "enabled", true, "protocol", "openid-connect", "publicClient",
                        false, "secret", UPSTREAM_SECRET, "standardFlowEnabled", true, "redirectUris",
                        List.of(issuer(PLATFORM) + "/broker/" + PROVIDER + "/endpoint")));
        create("/admin/realms/" + PLATFORM + "/identity-provider/instances", provider());
        companyId = idOf(create("/admin/realms/" + PLATFORM + "/organizations",
                Map.of("name", COMPANY, "alias", COMPANY, "domains", List.of(Map.of("name", DOMAIN)))));
        var organizations = new KeycloakOrganizations(SERVICE_ACCOUNT, PROPS);
        organizations.linkIdentityProvider(companyId, PROVIDER);
        organizations.route(companyId,
                new OrganizationRouting(List.of(DOMAIN), Set.of(DOMAIN), Map.of(DOMAIN, PROVIDER), Set.of(PROVIDER)));
    }

    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() {

        CREATED.reversed().forEach(
                path -> admin().delete().uri(path).retrieve().onStatus(HttpStatusCode::isError, (request, response) -> {
                }).toBodilessEntity());
        for (var user : get("/admin/realms/" + PLATFORM + "/users?search=" + DOMAIN)) {
            admin().delete().uri("/admin/realms/" + PLATFORM + "/users/" + user.get("id").asString()).retrieve()
                    .toBodilessEntity();
        }
    }

    @Test
    void removingAManagedMemberKeepsTheirAccount() throws Exception {

        // given
        var person = newColleague();
        var subject = signIn(person);
        assertThat(membershipType(subject)).isEqualTo("MANAGED");

        // when
        sut.removeMember(COMPANY, subject);

        // then
        assertThat(status("/admin/realms/" + PLATFORM + "/users/" + subject)).isEqualTo(HttpStatus.OK);
        assertThat(isMember(subject)).isFalse();
    }

    @Test
    void theirSubjectIsTheSameAtTheNextCompanyLogin() throws Exception {

        // given
        var person = newColleague();
        var subject = signIn(person);

        // when
        sut.removeMember(COMPANY, subject);

        // then
        assertThat(signIn(person)).isEqualTo(subject);
    }

    @Test
    void theNextCompanyLoginDoesNotAddThemAgain() throws Exception {

        // given
        var person = newColleague();
        var subject = signIn(person);
        sut.removeMember(COMPANY, subject);

        // when
        var next = signIn(person);

        // then
        assertThat(next).isEqualTo(subject);
        assertThat(isMember(subject)).isFalse();
    }

    @Test
    void lettingBackInMakesThemAMemberAgain() throws Exception {

        // given
        var person = newColleague();
        var subject = signIn(person);
        sut.removeMember(COMPANY, subject);

        // when
        sut.addMember(companyId, subject);

        // then
        assertThat(isMember(subject)).isTrue();
        assertThat(signIn(person)).isEqualTo(subject);
        assertThat(isMember(subject)).isTrue();
    }

    @Test
    void somebodyWhoseAccountIsGoneCannotBeLetBackIn() {

        // when / then
        assertThatThrownBy(() -> sut.addMember(companyId, UUID.randomUUID().toString()))
                .isInstanceOf(ConflictException.class).extracting("code").isEqualTo("account_gone");
    }

    @Test
    void removingSomebodyWhoIsNoMemberIsQuiet() throws Exception {

        // given
        var subject = signIn(newColleague());
        sut.removeMember(COMPANY, subject);

        // when / then
        assertThatCode(() -> sut.removeMember(COMPANY, subject)).doesNotThrowAnyException();
    }

    private static String newColleague() {

        var address = "colleague-" + UUID.randomUUID() + "@" + DOMAIN;
        create("/admin/realms/" + UPSTREAM + "/users",
                Map.of("username", address, "email", address, "emailVerified", true, "enabled", true, "firstName",
                        "Departing", "lastName", "Colleague", "credentials",
                        List.of(Map.of("type", "password", "value", "password", "temporary", false))));
        return address;
    }

    private static ObjectNode provider() {

        var source = JSON.readTree(get("/admin/realms/" + PLATFORM + "/identity-provider/instances/" + UPSTREAM)
                .toString().replaceAll("localhost:8081", SharedKeycloak.host() + ":" + SharedKeycloak.port()));
        var config = (ObjectNode) source.get("config").deepCopy();
        config.put("clientId", UPSTREAM_CLIENT);
        config.put("clientSecret", UPSTREAM_SECRET);
        var provider = JSON.createObjectNode();
        provider.put("alias", PROVIDER).put("providerId", "oidc").put("enabled", true).put("trustEmail", true);
        provider.set("config", config);
        return provider;
    }

    private static String membershipType(String subject) {

        return get(memberPath(subject)).path("membershipType").asString();
    }

    private static boolean isMember(String subject) {

        return status(memberPath(subject)) == HttpStatus.OK;
    }

    private static String memberPath(String subject) {

        return "/admin/realms/" + PLATFORM + "/organizations/" + companyId + "/members/" + subject;
    }

    private static HttpStatusCode status(String path) {

        return admin().get().uri(path).exchange((request, response) -> response.getStatusCode());
    }

    private static JsonNode get(String path) {

        return admin().get().uri(path).retrieve().body(JsonNode.class);
    }

    private static String create(String path, Object body) {

        var location = admin().post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body).retrieve()
                .toBodilessEntity().getHeaders().getLocation();
        assertThat(location).isNotNull();
        CREATED.add(location.getPath());
        return location.getPath();
    }

    private static String idOf(String path) {

        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static RestClient admin() {

        return RestClient.builder().baseUrl(SharedKeycloak.baseUrl())
                .defaultHeaders(headers -> headers.setBearerAuth(SharedKeycloak.adminToken())).build();
    }

    private static String issuer(String realm) {

        return SharedKeycloak.issuer(realm);
    }

    /** A fresh browser each time, so no session answers in place of a real sign-in. */
    private static String signIn(String username) throws Exception {

        try (var web = new WebClient()) {
            web.getOptions().setThrowExceptionOnScriptError(false);
            web.getOptions().setThrowExceptionOnFailingStatusCode(false);
            web.getOptions().setCssEnabled(false);
            var callback = new String[1];
            web.setWebConnection(new WebConnectionWrapper(web) {
                @Override
                public WebResponse getResponse(WebRequest request) throws IOException {

                    if (request.getUrl().getPort() != 3000) {
                        return super.getResponse(request);
                    }
                    callback[0] = request.getUrl().getQuery();
                    return new WebResponse(new WebResponseData("captured".getBytes(StandardCharsets.UTF_8), 200, "OK",
                            List.of(new NameValuePair("Content-Type", "text/html"))), request, 0);
                }
            });
            HtmlPage page = web.getPage(issuer(PLATFORM) + "/protocol/openid-connect/auth?client_id="
                    + SharedKeycloak.WEB_CLIENT + "&response_type=code&scope=openid&redirect_uri="
                    + URLEncoder.encode(APP_REDIRECT, StandardCharsets.UTF_8) + "&code_challenge=" + challenge()
                    + "&code_challenge_method=S256&kc_idp_hint=" + PROVIDER);
            page = submit(page, "kc-form-login", Map.of("username", username, "password", "password"));
            if (callback[0] == null) {
                page = submit(page, "kc-update-profile-form", Map.of());
            }
            assertThat(callback[0]).as("stopped at %s", page.asNormalizedText()).contains("code=");
            return subjectOf(callback[0].replaceAll(".*code=([^&]+).*", "$1"));
        }
    }

    private static HtmlPage submit(HtmlPage page, String formId, Map<String, String> values) throws IOException {

        HtmlForm form = page.getHtmlElementById(formId);
        values.forEach((name, value) -> ((HtmlInput) form.getInputByName(name)).setValue(value));
        HtmlElement button = form.getFirstByXPath(".//*[@type='submit']");
        return button.click();
    }

    private static String subjectOf(String code) {

        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", SharedKeycloak.WEB_CLIENT);
        form.add("client_secret", SharedKeycloak.WEB_CLIENT_SECRET);
        form.add("code", code);
        form.add("redirect_uri", APP_REDIRECT);
        form.add("code_verifier", VERIFIER);
        var tokens = RestClient.create().post().uri(issuer(PLATFORM) + "/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(JsonNode.class);
        var payload = tokens.get("id_token").asString().split("\\.")[1];
        var claims = JSON.readTree(new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8));
        assertThat(claims.get("identity_provider").asString()).isEqualTo(PROVIDER);
        return claims.get("sub").asString();
    }

    private static String challenge() throws Exception {

        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII)));
    }
}
