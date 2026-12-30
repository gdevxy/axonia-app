package dev.axonia.broker.adapter.out.keycloak;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.axonia.SharedKeycloak;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The first-broker-login flow roadmaps 0074 and 0073 install, asserted where it actually is rather than where a script
 * said it would be.
 *
 * <p>
 * {@code SharedKeycloak} runs {@code backend/keycloak/configure-first-broker-login.sh} against this container, so this
 * class is also the only thing in the build that proves that script works at all. Production has no other check: the
 * script's own read-back can only compare the server against what the same run intended, and nothing else in the gate
 * reads the flow.
 *
 * <p>
 * Nothing here asserts what the authenticators DO. That is the extension's own unit tests and the end-to-end drives in
 * {@link AliasLinkingProbeTest}. This class asserts only that they are installed where the design says they are, in the
 * order the design says - which is the half that a green extension test cannot see, and the half a hand-run script
 * quietly gets wrong.
 */
@Tag("integration")
class FirstBrokerLoginFlowTest {

    private static final String REALM = "axonia-dev";

    private static final String FLOW = "axonia first broker login";

    /**
     * The axonia authenticators the script installs, in the order they must run.
     *
     * <p>
     * The order is asserted as a sequence rather than one authenticator at a time, because it is the behaviour.
     * {@code axonia-sibling-link} keys on the upstream subject and never reads an address, so where it can answer it is
     * the stronger answer; {@code axonia-succession-link} keys on an address, inside a window a customer opened, and
     * only for somebody already federated on the predecessor connection. Run the address-keyed one first and an arrival
     * is linked on weaker evidence than the one ahead of it would have used.
     */
    private static final List<String> AUTHENTICATORS = List.of("axonia-sibling-link", "axonia-succession-link");

    /**
     * The built-in step both authenticators must sit in front of. It creates a brand new local user for any arrival it
     * does not recognise, and it recognises nobody arriving on a second alias of their connection or on the connection
     * that succeeded theirs, so running it first leaves no returning member to link. Being ahead of this is the whole
     * behaviour.
     */
    private static final String FALLBACK = "idp-create-user-if-unique";

    /**
     * The built-in subflow both authenticators belong in, named by the suffix rather than in full. Keycloak prefixes
     * the new flow's name onto every subflow alias when it copies a flow, so this subflow is really called "axonia
     * first broker login User creation or linking" - measured on 26.7.3. That prefixing rule is undocumented, so this
     * test discovers the alias the same way the script does rather than hardcoding the composed name.
     */
    private static final String SUBFLOW_SUFFIX = "User creation or linking";

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static String admin;

    @BeforeAll
    static void authenticate() throws Exception {

        admin = adminToken();
    }

    /**
     * The prerequisite everything else here rests on. The provider only exists because the extension jar is on the
     * server's provider path; {@code SharedKeycloak} copies it in, and Keycloak's {@code start-dev} re-augments on boot
     * to pick it up.
     *
     * <p>
     * <strong>This is documentation, not a live guard.</strong> It cannot fail: touching {@link SharedKeycloak}
     * initializes that class, which runs the script, whose step-0 preflight already dies on a server that does not know
     * an authenticator - so a missing jar aborts this class during initialization and never reaches this body. It is
     * kept because the fact is worth stating where a reader of this file will look for it, and because if that
     * preflight is ever removed this becomes the guard again.
     */
    @Test
    void theExtensionIsLoadedIntoTheServer() throws Exception {

        var providers = adminGet("/admin/realms/" + REALM + "/authentication/authenticator-providers");

        assertThat(idsOf(providers))
                .as("the container is missing an axonia authenticator, so the extension jar is absent or stale")
                .containsAll(AUTHENTICATORS);
    }

    /**
     * The binding is at the realm, not on each provider, and that is the point rather than a convenience: it is what
     * {@link #aProvisionedProviderInheritsItRatherThanNamingItsOwn} turns into an additive rollout.
     */
    @Test
    void theRealmBindsTheAxoniaFlow() throws Exception {

        assertThat(boundFlow())
                .as("the realm is still on its old first-broker-login flow, so nothing runs the authenticators")
                .isEqualTo(FLOW);
    }

    /**
     * Order and requirement together, because either on its own is a flow that looks configured and behaves exactly as
     * it did before: an execution at index 0 that is DISABLED never runs, and an ALTERNATIVE one behind
     * {@code idp-create-user-if-unique} runs only after a second person has already been created.
     *
     * <p>
     * The order is asserted as ONE sequence, not one authenticator at a time. A per-authenticator "am I at index 0"
     * check is satisfied by a subflow holding the right two steps at the front in the wrong order, which is exactly the
     * mistake worth catching: it is a link made on a weaker piece of evidence than the step ahead of it would have
     * used, and it looks entirely healthy from either authenticator's own point of view.
     */
    @Test
    void theAuthenticatorsLeadUserCreationOrLinkingInOrder() throws Exception {

        var children = directChildrenOfUserCreationOrLinking();

        for (var authenticator : AUTHENTICATORS) {
            assertThat(onlyWithProviderId(children, authenticator).get("requirement").asString())
                    .as("%s is in the flow but its requirement means it will never run", authenticator)
                    .isEqualTo("ALTERNATIVE");
        }
        assertThat(withProviderId(children, FALLBACK))
                .as("expected exactly one '%s': with none, an arrival that no axonia authenticator recognises gets no "
                        + "account created at all", FALLBACK)
                .hasSize(1);

        var expected = Stream.concat(AUTHENTICATORS.stream(), Stream.of(FALLBACK)).toList();
        assertThat(providerIdsInIndexOrder(children).stream().limit(expected.size()).toList()).as(
                "the subflow does not lead with %s, so an arrival is created as a new user before a link is "
                        + "attempted, or is linked on weaker evidence than the step ahead of it would have used",
                expected).isEqualTo(expected);
    }

    /**
     * The measurement the whole additive-rollout claim rests on, re-taken on every gate run rather than trusted.
     *
     * <p>
     * A provider is created here exactly the way {@code KeycloakIdentityBrokerAdapter} creates one - alias, providerId,
     * displayName, enabled, hideOnLogin, config, and nothing else - and the assertion is that Keycloak stores no
     * {@code firstBrokerLoginFlowAlias} for it at all. That absence is what makes every customer connection already
     * live in production inherit the new flow the instant the realm is rebound, with no per-connection migration. If
     * this ever comes back naming a flow, the rollout stops being additive and every existing connection needs a write.
     *
     * <p>
     * It is also LINKED TO AN ORGANIZATION AND ROUTED TO, because the adapter goes on to
     * {@code KeycloakOrganizations.linkIdentityProvider} and {@code KeycloakOrganizations.route}, and a provider
     * without either is not the shape production actually has. Since Keycloak 26.8 that shape is a {@code MANAGED} link
     * with auto-membership in the provider's {@code organizationLinks}, and an Organization domain naming the provider
     * in its {@code identityProviderAlias} with {@code autoRedirect} on. The link and the route are what make
     * email-domain routing pick the provider, so they are not cosmetic; measured on 26.7.3 the link still left
     * {@code firstBrokerLoginFlowAlias} absent, but "the answer happens to be the same" is only known by asking.
     *
     * <p>
     * The URLs are {@code https}, and not because this provider is ever reached: Keycloak refuses an {@code http}
     * authorization URL outright with "requires secure connections", so an {@code http} one fails the create with a 400
     * that has nothing to do with what is being measured.
     */
    @Test
    void aProvisionedProviderInheritsItRatherThanNamingItsOwn() throws Exception {

        var alias = "flow-inheritance-probe";
        var organizationId = "";
        try {
            adminPost("/admin/realms/" + REALM + "/organizations", """
                    {"name":"Flow inheritance probe","alias":"%s","domains":[{"name":"%s.example"}]}
                    """.formatted(alias, alias));
            organizationId = organizationIdOf(alias);

            adminPost("/admin/realms/" + REALM + "/identity-provider/instances",
                    """
                            {"alias":"%s","providerId":"oidc","displayName":"Flow inheritance probe","enabled":true,
                             "hideOnLogin":true,
                             "config":{"clientId":"probe","clientSecret":"probe",
                                       "authorizationUrl":"https://idp.invalid/authorize","tokenUrl":"https://idp.invalid/token"}}
                            """
                            .formatted(alias));
            // The body really is a bare JSON string, not an object. Same as the adapter sends.
            adminPost("/admin/realms/" + REALM + "/organizations/" + organizationId + "/identity-providers",
                    "\"" + alias + "\"");
            adminPut("/admin/realms/" + REALM + "/organizations/" + organizationId + "/identity-providers/" + alias,
                    "{\"autoMembership\":true,\"membershipType\":\"MANAGED\"}");
            routeDomain(organizationId, alias + ".example", alias);

            var provider = JSON.readTree(adminGet("/admin/realms/" + REALM + "/identity-provider/instances/" + alias));

            var linkedOrganization = organizationId;
            assertThat(provider.path("organizationLinks").valueStream()
                    .filter(link -> linkedOrganization.equals(link.path("organizationId").asString(""))
                            && "MANAGED".equals(link.path("membershipType").asString(""))
                            && link.path("autoMembership").asBoolean(false))
                    .toList())
                    .as("the provider is not linked to its organization as MANAGED, so this is not the shape "
                            + "production has: %s", provider.path("organizationLinks"))
                    .hasSize(1);
            assertThat(routedDomainsOf(organizationId, alias))
                    .as("the organization does not route the provider's domain to it, so this is not the shape "
                            + "production has")
                    .containsExactly(alias + ".example");
            assertThat(provider.path("firstBrokerLoginFlowAlias").isMissingNode()).as(
                    "a provisioned provider names its own first-broker-login flow (%s), so it does NOT inherit the "
                            + "realm's - the rollout is no longer additive and every live connection needs a write",
                    provider.path("firstBrokerLoginFlowAlias")).isTrue();
        } finally {
            // Unroute, unlink, then the provider, then the organization. The realm outlives this class and every other
            // Keycloak test shares it, so a probe organization left behind would sit in the ?search= results the broker
            // tests filter through.
            if (!organizationId.isEmpty()) {
                unrouteDomain(organizationId, alias + ".example");
                adminDelete(
                        "/admin/realms/" + REALM + "/organizations/" + organizationId + "/identity-providers/" + alias);
            }
            adminDelete("/admin/realms/" + REALM + "/identity-provider/instances/" + alias);
            if (!organizationId.isEmpty()) {
                adminDelete("/admin/realms/" + REALM + "/organizations/" + organizationId);
            }
        }
    }

    /**
     * Idempotency, which is the property production re-runs depend on and the one a script gets wrong invisibly: a
     * second {@code POST .../executions/execution} adds a SECOND copy of the same authenticator rather than being
     * ignored, and a subflow holding two of them is a flow nobody wrote.
     *
     * <p>
     * The whole flat executions listing is compared, not just the authenticator's own entry, so a re-run that reordered
     * or re-required anything else in the flow is caught too.
     *
     * <p>
     * The realm binding is re-asserted here as well rather than left to {@link #theRealmBindsTheAxoniaFlow}. That test
     * would catch a re-run which unbound the realm only if JUnit happened to run it afterwards, and a guarantee that
     * depends on method ordering is not one.
     */
    @Test
    void runningTheScriptAgainChangesNothing() throws Exception {

        var before = adminGet("/admin/realms/" + REALM + "/authentication/flows/" + enc(FLOW) + "/executions");

        SharedKeycloak.configureFirstBrokerLogin();

        var after = adminGet("/admin/realms/" + REALM + "/authentication/flows/" + enc(FLOW) + "/executions");
        assertThat(JSON.readTree(after)).as("a second run of the script changed the flow")
                .isEqualTo(JSON.readTree(before));
        assertThat(boundFlow()).as("a second run of the script left the realm on a different first-broker-login flow")
                .isEqualTo(FLOW);
    }

    // -------------------------------------------------------------------------
    // Finding the subflow the way the script finds it
    // -------------------------------------------------------------------------

    /**
     * The direct children of the "User creation or linking" subflow, and only those.
     *
     * <p>
     * Asked for through the subflow's own alias rather than filtered out of the parent flow's listing, because
     * {@code level} and {@code index} are relative to a parent: in the parent's flat listing several unrelated
     * executions also read as level 1, index 0, and an assertion about "index 0 at the same level" would compare this
     * authenticator against the conditional-organization subflow's first step.
     */
    private static JsonNode directChildrenOfUserCreationOrLinking() throws Exception {

        var executions = JSON
                .readTree(adminGet("/admin/realms/" + REALM + "/authentication/flows/" + enc(FLOW) + "/executions"));

        var subflowIds = executions.valueStream()
                .filter(e -> e.path("authenticationFlow").asBoolean(false)
                        && e.path("displayName").asString("").endsWith(SUBFLOW_SUFFIX))
                .map(e -> e.get("flowId").asString()).toList();
        assertThat(subflowIds).as("expected exactly one subflow of '%s' named '... %s'", FLOW, SUBFLOW_SUFFIX)
                .hasSize(1);

        var subflow = JSON
                .readTree(adminGet("/admin/realms/" + REALM + "/authentication/flows/" + subflowIds.getFirst()));
        var children = JSON.readTree(adminGet("/admin/realms/" + REALM + "/authentication/flows/"
                + enc(subflow.get("alias").asString()) + "/executions"));

        var direct = JSON.createArrayNode();
        children.valueStream().filter(e -> e.path("level").asInt(-1) == 0).forEach(direct::add);
        return direct;
    }

    private static List<JsonNode> withProviderId(JsonNode executions, String providerId) {

        return executions.valueStream().filter(e -> providerId.equals(e.path("providerId").asString(""))).toList();
    }

    private static JsonNode onlyWithProviderId(JsonNode executions, String providerId) {

        var matches = withProviderId(executions, providerId);
        assertThat(matches)
                .as("expected exactly one '%s' among the subflow's direct children: %s", providerId, executions)
                .hasSize(1);
        return matches.getFirst();
    }

    /**
     * The subflow's steps as the server orders them, sorted by {@code index} rather than read off the listing's own
     * order: index is the thing being asserted, so taking the sequence from the order the JSON happened to arrive in
     * would be assuming the answer. A subflow entry carries no {@code providerId} and reads as an empty string, which
     * is what any expected sequence should compare unequal to.
     */
    private static List<String> providerIdsInIndexOrder(JsonNode executions) {

        return executions.valueStream().sorted(Comparator.comparingInt(e -> e.path("index").asInt()))
                .map(e -> e.path("providerId").asString("")).toList();
    }

    private static List<String> idsOf(String representations) {

        return JSON.readTree(representations).valueStream().map(node -> node.get("id").asString()).toList();
    }

    /**
     * The flow the realm runs for first broker login.
     *
     * <p>
     * Read through {@code path(...).asString(default)} rather than {@code get(...).asString()}: the key being absent is
     * one of the failures this is here to report, and {@code get} would throw a NullPointerException on the way to the
     * {@code .as(...)} message instead of producing it.
     */
    private static String boundFlow() throws Exception {

        return JSON.readTree(adminGet("/admin/realms/" + REALM)).path("firstBrokerLoginFlow").asString("");
    }

    /**
     * {@code ?search=} is a substring match, and the realm is shared with the other Keycloak tests, so the result is
     * filtered down to the exact alias rather than indexed at zero.
     */
    private static String organizationIdOf(String alias) throws Exception {

        var found = JSON.readTree(adminGet("/admin/realms/" + REALM + "/organizations?search=" + enc(alias)));
        var matches = found.valueStream().filter(o -> alias.equals(o.path("alias").asString(""))).toList();
        assertThat(matches).as("expected exactly one organization aliased '%s'", alias).hasSize(1);
        return matches.getFirst().get("id").asString();
    }

    /**
     * Binds the Organization's one domain to the provider the way {@code KeycloakOrganizations.route} does: the fetched
     * representation sent back whole with only {@code domains} replaced, because Keycloak refuses a body without
     * {@code name} and {@code alias}.
     */
    private static void routeDomain(String organizationId, String domain, String alias) throws Exception {

        putDomain(organizationId, JSON.createObjectNode().put("name", domain).put("verified", false)
                .put("identityProviderAlias", alias).put("autoRedirect", true));
    }

    private static void unrouteDomain(String organizationId, String domain) throws Exception {

        putDomain(organizationId,
                JSON.createObjectNode().put("name", domain).put("verified", false).put("autoRedirect", false));
    }

    private static void putDomain(String organizationId, ObjectNode domain) throws Exception {

        var organization = (ObjectNode) JSON
                .readTree(adminGet("/admin/realms/" + REALM + "/organizations/" + organizationId));
        organization.set("domains", JSON.createArrayNode().add(domain));
        adminPut("/admin/realms/" + REALM + "/organizations/" + organizationId, JSON.writeValueAsString(organization));
    }

    /** The Organization's domains that send a matching address to {@code alias}. */
    private static List<String> routedDomainsOf(String organizationId, String alias) throws Exception {

        return JSON.readTree(adminGet("/admin/realms/" + REALM + "/organizations/" + organizationId)).path("domains")
                .valueStream().filter(d -> alias.equals(d.path("identityProviderAlias").asString(""))
                        && d.path("autoRedirect").asBoolean(false))
                .map(d -> d.path("name").asString("")).toList();
    }

    // -------------------------------------------------------------------------
    // Admin API
    // -------------------------------------------------------------------------

    private static String adminToken() throws Exception {

        var form = "grant_type=password&client_id=admin-cli&username=admin&password=admin";
        var response = HTTP.send(HttpRequest
                .newBuilder(URI.create(SharedKeycloak.baseUrl() + "/realms/master" + "/protocol/openid-connect/token"))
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

    private static void adminPut(String path, String json) throws Exception {

        var response = HTTP.send(HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                .header("Authorization", "Bearer " + admin).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("PUT %s: %s", path, response.body()).isEqualTo(204);
    }

    private static void adminDelete(String path) throws Exception {

        var response = HTTP.send(
                HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                        .header("Authorization", "Bearer " + admin).DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("DELETE %s: %s", path, response.body()).isIn(200, 204, 404);
    }

    /**
     * Percent-encodes one PATH segment. Every alias here contains spaces, and {@code URLEncoder} is form encoding: it
     * writes a space as {@code +}, which is a literal plus inside a path and made Keycloak answer "Flow not found" for
     * a flow that was sitting right there.
     */
    private static String enc(String value) {

        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
