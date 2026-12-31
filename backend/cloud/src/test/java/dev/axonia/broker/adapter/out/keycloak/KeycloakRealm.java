package dev.axonia.broker.adapter.out.keycloak;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import dev.axonia.SharedKeycloak;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Provisions connections, Organizations and people on the {@link SharedKeycloak}, in the shape axonia gives them, and
 * takes everything it added away again on {@link #close()}.
 */
final class KeycloakRealm implements AutoCloseable {

    static final String BROKERED = "axonia-dev";
    static final String UPSTREAM = "customer-acme";
    static final String PASSWORD = "password";

    private static final String REALMS = "/admin/realms/";
    private static final String UPSTREAM_CLIENT = "axonia-broker";
    private static final String UPSTREAM_PROFILE = REALMS + UPSTREAM + "/users/profile";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private final List<String> added = new ArrayList<>();
    private final String upstreamClientPath;
    private final JsonNode upstreamClientAsFound;
    private final JsonNode upstreamProfileAsFound;
    private String organizationPath;

    KeycloakRealm() {

        var clients = get(REALMS + UPSTREAM + "/clients?clientId=" + UPSTREAM_CLIENT);
        upstreamClientPath = REALMS + UPSTREAM + "/clients/" + clients.get(0).get("id").asString();
        upstreamClientAsFound = get(upstreamClientPath);
        var open = (ObjectNode) upstreamClientAsFound.deepCopy();
        open.set("redirectUris", JSON.createArrayNode().add(SharedKeycloak.issuer(BROKERED) + "/broker/*"));
        put(upstreamClientPath, open);
        upstreamProfileAsFound = get(UPSTREAM_PROFILE);
        put(UPSTREAM_PROFILE, withAnOptionalAddress(upstreamProfileAsFound));
    }

    private static JsonNode withAnOptionalAddress(JsonNode profile) {

        var relaxed = profile.deepCopy();
        relaxed.path("attributes").valueStream().filter(attribute -> "email".equals(attribute.path("name").asString()))
                .forEach(attribute -> ((ObjectNode) attribute).remove("required"));
        return relaxed;
    }

    /** A provider a person signs in with on their own account: it belongs to no connection and no Organization. */
    void socialProvider(String alias) {

        var provider = oidcProvider(alias);
        provider.put("firstBrokerLoginFlowAlias", "first broker login");
        addProvider(alias, provider);
    }

    /** GitHub, as production connects it, with its addresses pointed at {@code url}. */
    void githubProvider(String alias, String url) {

        var provider = provider(alias, "github");
        provider.put("firstBrokerLoginFlowAlias", "first broker login");
        provider.set("config", JSON.createObjectNode().put("clientId", "axonia").put("clientSecret", "stub")
                .put("baseUrl", url).put("apiUrl", url));
        addProvider(alias, provider);
        var name = JSON.createObjectNode().put("name", "name-importer").put("identityProviderAlias", alias)
                .put("identityProviderMapper", "github-user-attribute-mapper");
        name.set("config", JSON.createObjectNode().put("syncMode", "FORCE").put("jsonField", "name")
                .put("userAttribute", "displayName"));
        post(REALMS + BROKERED + "/identity-provider/instances/" + alias + "/mappers", name);
    }

    void oidcConnection(String alias, String connection) {

        oidcConnectionWithoutImporters(alias, connection);
        oidcImporters(alias, "IMPORT");
    }

    void oidcConnectionWithoutImporters(String alias, String connection) {

        var provider = oidcProvider(alias);
        ((ObjectNode) provider.get("config")).put("axonia.connection", connection).put("syncMode", "FORCE");
        addProvider(alias, provider);
    }

    void oidcImporters(String alias, String syncMode) {

        addMapper(alias, "oidc-user-attribute-idp-mapper", syncMode, "email", "claim", "email");
        addMapper(alias, "oidc-user-attribute-idp-mapper", syncMode, "groups", "claim", "groups");
    }

    void samlConnection(String alias, String connection) {

        samlConnectionWithoutImporters(alias, connection);
        samlImporters(alias, "IMPORT");
    }

    void samlImporters(String alias, String syncMode) {

        addMapper(alias, "saml-user-attribute-idp-mapper", syncMode, "email", "attribute.name", "email");
        addMapper(alias, "saml-user-attribute-idp-mapper", syncMode, "groups", "attribute.name", "groups");
    }

    void samlConnectionWithoutImporters(String alias, String connection) {

        var entity = "urn:axonia:test:" + alias;
        addSamlEntity(entity);
        var provider = provider(alias, "saml");
        provider.set("config",
                JSON.createObjectNode().put("entityId", entity).put("idpEntityId", SharedKeycloak.issuer(UPSTREAM))
                        .put("singleSignOnServiceUrl", SharedKeycloak.issuer(UPSTREAM) + "/protocol/saml")
                        .put("nameIDPolicyFormat", "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress")
                        .put("principalType", "SUBJECT").put("postBindingResponse", "true")
                        .put("postBindingAuthnRequest", "true").put("wantAssertionsSigned", "false")
                        .put("validateSignature", "false").put("axonia.connection", connection)
                        .put("syncMode", "FORCE"));
        addProvider(alias, provider);
    }

    /** Has the company name its people by their address in the SAML subject itself, as many do. */
    void nameSamlSubjectsByAddress(String alias) {

        var client = (ObjectNode) get(REALMS + UPSTREAM + "/clients?clientId=" + encode("urn:axonia:test:" + alias))
                .get(0);
        ((ObjectNode) client.get("attributes")).put("saml_name_id_format", "email");
        put(REALMS + UPSTREAM + "/clients/" + client.get("id").asString(), client);
    }

    /** What a deleted connection leaves behind: accounts, and no provider or link of its own. */
    void deleteProvider(String alias) {
        delete(REALMS + BROKERED + "/identity-provider/instances/" + alias);
    }

    /** Offers the page somebody changes their address on, which a realm may switch on. */
    void offerTheAddressPage(boolean offered) {

        var path = REALMS + BROKERED + "/authentication/required-actions/UPDATE_EMAIL";
        put(path, ((ObjectNode) get(path)).put("enabled", offered));
    }

    void givePassword(String subject) {

        put(REALMS + BROKERED + "/users/" + subject + "/reset-password",
                JSON.createObjectNode().put("type", "password").put("value", PASSWORD).put("temporary", false));
    }

    void unlink(String subject, String alias) {
        delete(REALMS + BROKERED + "/users/" + subject + "/federated-identity/" + alias);
    }

    List<String> providersLinkedTo(String subject) {

        return get(REALMS + BROKERED + "/users/" + subject + "/federated-identity").valueStream()
                .map(link -> link.get("identityProvider").asString()).toList();
    }

    /** An Organization with no proven domain yet, which is why it carries the placeholder axonia gives one. */
    void organization(String name, String... aliases) {

        var body = JSON.createObjectNode().put("name", name).put("alias", name);
        body.set("domains", JSON.createArrayNode().add(JSON.createObjectNode().put("name", name + ".hub.invalid")));
        organizationPath = REALMS + BROKERED + "/organizations/" + post(REALMS + BROKERED + "/organizations", body);
        added.add(organizationPath);
        for (var alias : aliases) {
            linkToTheOrganization(alias);
        }
    }

    void linkToTheOrganization(String alias) {

        post(organizationPath + "/identity-providers", JSON.getNodeFactory().stringNode(alias));
        put(organizationPath + "/identity-providers/" + alias,
                JSON.createObjectNode().put("autoMembership", true).put("membershipType", "MANAGED"));
    }

    /** What provisioning writes once a domain is proven: the Organization's domain, bound to one of its providers. */
    void prove(String domain, String alias) {
        route(domain, alias, true);
    }

    /** What it writes when the domain stands on the word of a directory instead of on a record in its zone. */
    void vouch(String domain, String alias) {
        route(domain, alias, false);
    }

    private void route(String domain, String alias, boolean verified) {

        var organization = (ObjectNode) get(organizationPath);
        var domains = JSON.createArrayNode();
        organization.path("domains").valueStream().filter(held -> !domain.equals(held.path("name").asString("")))
                .forEach(domains::add);
        domains.add(JSON.createObjectNode().put("name", domain).put("verified", verified)
                .put("identityProviderAlias", alias).put("autoRedirect", true));
        organization.set("domains", domains);
        put(organizationPath, organization);
    }

    void hardcode(String alias, String attribute, String value) {

        var mapper = JSON.createObjectNode().put("name", "hardcoded-" + attribute).put("identityProviderAlias", alias)
                .put("identityProviderMapper", "hardcoded-attribute-idp-mapper");
        mapper.set("config", JSON.createObjectNode().put("syncMode", "FORCE").put("attribute", attribute)
                .put("attribute.value", value));
        post(REALMS + BROKERED + "/identity-provider/instances/" + alias + "/mappers", mapper);
    }

    /** A person in the company's directory; without an address when {@code email} is null. */
    String upstreamPerson(String username, String email, String... groups) {

        var person = JSON.createObjectNode().put("username", username).put("enabled", true).put("firstName", "Probe")
                .put("lastName", "Person");
        if (email != null) {
            person.put("email", email).put("emailVerified", true);
        }
        var memberships = JSON.createArrayNode();
        Set.of(groups).forEach(memberships::add);
        person.set("groups", memberships);
        person.set("credentials", JSON.createArrayNode()
                .add(JSON.createObjectNode().put("type", "password").put("value", PASSWORD).put("temporary", false)));
        var id = post(REALMS + UPSTREAM + "/users", person);
        added.add(REALMS + UPSTREAM + "/users/" + id);
        return id;
    }

    void joinUpstreamGroup(String upstreamId, String groupId) {
        put(REALMS + UPSTREAM + "/users/" + upstreamId + "/groups/" + groupId, JSON.createObjectNode());
    }

    /** One account signing in through a second provider as well, as somebody who linked it themselves would have. */
    void link(String subject, String alias, String upstreamId) {

        post(REALMS + BROKERED + "/users/" + subject + "/federated-identity/" + alias,
                JSON.createObjectNode().put("userId", upstreamId).put("userName", upstreamId));
    }

    void leaveUpstreamGroups(String upstreamId) {

        get(REALMS + UPSTREAM + "/users/" + upstreamId + "/groups").valueStream().forEach(
                group -> delete(REALMS + UPSTREAM + "/users/" + upstreamId + "/groups/" + group.get("id").asString()));
    }

    String upstreamGroup(String name) {

        var id = post(REALMS + UPSTREAM + "/groups", JSON.createObjectNode().put("name", name));
        added.add(REALMS + UPSTREAM + "/groups/" + id);
        return id;
    }

    /** An account that already holds an address, however it came by it. */
    String accountHolding(String username, String email) {

        var id = post(REALMS + BROKERED + "/users", JSON.createObjectNode().put("username", username)
                .put("email", email).put("enabled", true).put("emailVerified", true));
        added.add(REALMS + BROKERED + "/users/" + id);
        return id;
    }

    JsonNode account(String subject) {
        return get(REALMS + BROKERED + "/users/" + subject);
    }

    /** The name Keycloak keeps on the link between an account and a provider. */
    String linkName(String subject, String alias) {

        return get(REALMS + BROKERED + "/users/" + subject + "/federated-identity").valueStream()
                .filter(link -> alias.equals(link.get("identityProvider").asString())).findFirst().orElseThrow()
                .get("userName").asString();
    }

    void moveUpstream(String upstreamId, String email) {

        var person = (ObjectNode) get(REALMS + UPSTREAM + "/users/" + upstreamId);
        put(REALMS + UPSTREAM + "/users/" + upstreamId, person.put("email", email).put("emailVerified", true));
    }

    void join(String subject) {
        post(organizationPath + "/members", JSON.getNodeFactory().stringNode(subject));
    }

    void leave(String subject) {
        delete(organizationPath + "/members/" + subject);
    }

    boolean hasAccount(String subject) {
        return send("GET", REALMS + BROKERED + "/users/" + subject, null, 200, 404).statusCode() == 200;
    }

    boolean isMember(String subject) {

        return get(organizationPath + "/members?max=100").valueStream()
                .anyMatch(member -> subject.equals(member.get("id").asString()));
    }

    void removeWhenDone(String subject) {

        var path = REALMS + BROKERED + "/users/" + subject;
        if (!added.contains(path)) {
            added.add(path);
        }
    }

    @Override
    public void close() {

        added.reversed().forEach(KeycloakRealm::delete);
        put(upstreamClientPath, upstreamClientAsFound);
        put(UPSTREAM_PROFILE, upstreamProfileAsFound);
    }

    private static ObjectNode oidcProvider(String alias) {

        var template = JSON.readTree(get(REALMS + BROKERED + "/identity-provider/instances/" + UPSTREAM).toString()
                .replace("localhost:8081", SharedKeycloak.host() + ":" + SharedKeycloak.port()));
        var config = (ObjectNode) template.get("config");
        config.remove("syncMode");
        config.put("clientSecret", "broker-secret");
        var provider = provider(alias, "oidc");
        provider.set("config", config);
        return provider;
    }

    private static ObjectNode provider(String alias, String protocol) {

        return JSON.createObjectNode().put("alias", alias).put("providerId", protocol).put("displayName", alias)
                .put("enabled", true).put("hideOnLogin", true).put("trustEmail", true);
    }

    private void addProvider(String alias, ObjectNode provider) {

        post(REALMS + BROKERED + "/identity-provider/instances", provider);
        added.add(REALMS + BROKERED + "/identity-provider/instances/" + alias);
    }

    private static void addMapper(String alias, String type, String syncMode, String attribute, String sourceKey,
            String source) {

        var mapper = JSON.createObjectNode().put("name", attribute + "-importer").put("identityProviderAlias", alias)
                .put("identityProviderMapper", type);
        mapper.set("config", JSON.createObjectNode().put("syncMode", syncMode).put("user.attribute", attribute)
                .put(sourceKey, source));
        post(REALMS + BROKERED + "/identity-provider/instances/" + alias + "/mappers", mapper);
    }

    private void addSamlEntity(String entity) {

        var client = JSON.createObjectNode().put("clientId", entity).put("protocol", "saml").put("enabled", true)
                .put("fullScopeAllowed", true);
        client.set("redirectUris", JSON.createArrayNode().add(SharedKeycloak.issuer(BROKERED) + "/broker/*"));
        client.set("attributes",
                JSON.createObjectNode().put("saml.assertion.signature", "false").put("saml.server.signature", "false")
                        .put("saml.client.signature", "false").put("saml_name_id_format", "username")
                        .put("saml_force_name_id_format", "true"));
        var email = JSON.createObjectNode().put("name", "email").put("protocol", "saml").put("protocolMapper",
                "saml-user-property-mapper");
        email.set("config", JSON.createObjectNode().put("user.attribute", "email").put("attribute.name", "email")
                .put("attribute.nameformat", "Basic"));
        var groups = JSON.createObjectNode().put("name", "groups").put("protocol", "saml").put("protocolMapper",
                "saml-group-membership-mapper");
        groups.set("config", JSON.createObjectNode().put("attribute.name", "groups")
                .put("attribute.nameformat", "Basic").put("single", "true").put("full.path", "false"));
        client.set("protocolMappers", JSON.createArrayNode().add(email).add(groups));
        added.add(REALMS + UPSTREAM + "/clients/" + post(REALMS + UPSTREAM + "/clients", client));
    }

    // -------------------------------------------------------------------------
    // Admin API
    // -------------------------------------------------------------------------

    private static JsonNode get(String path) {
        return JSON.readTree(send("GET", path, null, 200).body());
    }

    private static void put(String path, JsonNode body) {
        send("PUT", path, body, 200, 204);
    }

    private static void delete(String path) {
        send("DELETE", path, null, 200, 204, 404);
    }

    /** Creates a resource and answers its id, or an empty string for one Keycloak gives no location. */
    private static String post(String path, JsonNode body) {

        var location = send("POST", path, body, 201, 204).headers().firstValue("Location").orElse("");
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private static HttpResponse<String> send(String method, String path, JsonNode body, Integer... expected) {

        var request = HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                .header("Authorization", "Bearer " + SharedKeycloak.adminToken())
                .header("Content-Type", "application/json")
                .method(method,
                        body == null
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        try {
            var response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isIn((Object[]) expected);
            return response;
        } catch (IOException e) {
            throw new IllegalStateException(method + " " + path, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(method + " " + path, e);
        }
    }

    static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
