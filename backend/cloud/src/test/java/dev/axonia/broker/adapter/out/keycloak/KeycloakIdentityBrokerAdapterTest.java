package dev.axonia.broker.adapter.out.keycloak;

import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.RequestMatcher;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerConnectionSpec;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRerouteSpec;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheckSpec;
import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.BrokerVerificationException;
import dev.axonia.broker.domain.DomainSettlement;
import dev.axonia.broker.domain.OrganizationDomain;
import dev.axonia.broker.domain.ProvedDomain;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ValidationException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Unit test for {@link KeycloakIdentityBrokerAdapter}.
 *
 * <p>
 * Uses {@link MockRestServiceServer} bound to a {@link RestClient.Builder} so that all HTTP expectations are verified
 * against the adapter's outbound calls without a live Keycloak.
 *
 * <p>
 * Every HTTP call the adapter makes under each path is registered as an expectation - an unexpected call would fail the
 * mock.
 */
class KeycloakIdentityBrokerAdapterTest {

    private static final String BASE_URL = "http://kc";
    private static final String REALM = "axonia";
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String ORG_SEARCH_URL = BASE_URL + "/admin/realms/" + REALM + "/organizations?q=alias:default";
    private static final String ORG_CREATE_URL = BASE_URL + "/admin/realms/" + REALM + "/organizations";
    private static final String IDP_ALIAS_URL = BASE_URL + "/admin/realms/" + REALM
            + "/identity-provider/instances/acme-okta";
    private static final String IDP_BASE_URL = BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances";
    private static final String DERIVED_ALIAS_URL = IDP_BASE_URL + "/acme-okta-second";
    private static final String DERIVED_MAPPERS_URL = DERIVED_ALIAS_URL + "/mappers";
    private static final String MAPPERS_URL = BASE_URL + "/admin/realms/" + REALM
            + "/identity-provider/instances/acme-okta/mappers";
    private static final String ORG_LINK_URL = BASE_URL + "/admin/realms/" + REALM
            + "/organizations/org-1/identity-providers";
    private static final String TOKEN_JSON = "{\"access_token\":\"tok\",\"token_type\":\"Bearer\",\"expires_in\":300}";

    // existing mappers: email/name/picture correct, groups-importer still the dead type
    private static final String EXISTING_MAPPERS_WITH_DEAD_GROUPS_JSON = """
            [
             {"id":"m1","name":"email-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"email","claim":"email"}},
             {"id":"m2","name":"display-name-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"displayName","claim":"name"}},
             {"id":"m3","name":"groups-importer","identityProviderMapper":"oidc-group-idp-mapper",
              "config":{"syncMode":"FORCE","claim":"groups"}},
             {"id":"m4","name":"picture-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"INHERIT","user.attribute":"picture","claim":"picture"}}
            ]""";

    private static final String HEALTHY_MAPPERS_JSON = """
            [
             {"id":"m1","name":"email-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"email","claim":"email"}},
             {"id":"m2","name":"display-name-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"displayName","claim":"name"}},
             {"id":"m3","name":"groups-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"groups","claim":"groups"}},
             {"id":"m4","name":"picture-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"INHERIT","user.attribute":"picture","claim":"picture"}}
            ]""";
    /** The fifth carries no user.attribute key, so it imports nothing and contributes no violation. */
    private static final String MAPPERS_WITH_ONE_IMPORTING_NOTHING_JSON = """
            [
             {"id":"m1","name":"email-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"email","claim":"email"}},
             {"id":"m2","name":"display-name-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"displayName","claim":"name"}},
             {"id":"m3","name":"groups-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"groups","claim":"groups"}},
             {"id":"m4","name":"picture-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"INHERIT","user.attribute":"picture","claim":"picture"}},
             {"id":"m5","name":"badge","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"INHERIT","claim":"badge"}}
            ]""";
    private static final String SUPPORTED_TYPES_JSON = """
            {"oidc-user-attribute-idp-mapper":{},"oidc-username-idp-mapper":{},"hardcoded-attribute-idp-mapper":{}}""";
    private static final String PROFILE_JSON = """
            {"attributes":[{"name":"username"},{"name":"email"},{"name":"displayName"},{"name":"picture"},
                           {"name":"groups","multivalued":true}]}""";
    private static final String MAPPER_TYPES_URL = IDP_ALIAS_URL + "/mapper-types";
    private static final String PROFILE_URL = BASE_URL + "/admin/realms/" + REALM + "/users/profile";

    /** One Organization domain as Keycloak 26.8 reports it once routed: bound to a provider that it redirects to. */
    private static String routedDomain(String name, String alias) {
        return "{\"name\":\"" + name + "\",\"verified\":false,\"identityProviderAlias\":\"" + alias
                + "\",\"autoRedirect\":true}";
    }

    /** One Organization domain as Keycloak 26.8 reports it while it routes to no provider. */
    private static String unroutedDomain(String name) {
        return "{\"name\":\"" + name + "\",\"verified\":false,\"autoRedirect\":false}";
    }

    private static String organizationJson(String id, String alias, String... domains) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + alias + "\",\"alias\":\"" + alias + "\",\"domains\":["
                + String.join(",", domains) + "]}";
    }

    private static String defaultOrganization(String... domains) {
        return organizationJson("org-1", "default", domains);
    }

    /** What {@code KeycloakOrganizations.linkIdentityProvider} leaves on a provider: a MANAGED link to org-1. */
    private static final String MANAGED_LINK_TO_ORG_1 = """
            "organizationLinks":[{"organizationId":"org-1","autoMembership":true,"membershipType":"MANAGED"}],""";

    // Verification reads the identity provider back and then the organization, so a healthy run needs a
    // representation that satisfies every assertion the verifier makes for the connection's protocol.
    private static final String ORG_WITH_DOMAIN_JSON = "["
            + defaultOrganization(routedDomain("acme.example", "acme-okta")) + "]";
    /**
     * The issuer and the endpoint set every OIDC write contributes, spelled once because three fixtures below need it.
     * Not because these tests are about discovery, but because {@code OidcBrokerConfigAssertions} asserts every key
     * provisioning writes: a provider read back without them is one Keycloak is holding in a state no OIDC write ever
     * produces.
     */
    private static final String OIDC_ENDPOINT_KEYS = """
            "issuer":"https://okta/acme","authorizationUrl":"https://okta/acme/authorize",\
            "tokenUrl":"https://okta/acme/token","jwksUrl":"https://okta/acme/keys",\
            "useJwksUrl":"true","validateSignature":"true",""";

    private static final String HEALTHY_OIDC_IDP_JSON = "{\"alias\":\"acme-okta\"," + MANAGED_LINK_TO_ORG_1
            + "\"config\":{" + OIDC_ENDPOINT_KEYS + "\"axonia.connection\":\"acme-okta\"}}";
    private static final String HEALTHY_SAML_IDP_JSON = "{\"alias\":\"acme-saml\"," + MANAGED_LINK_TO_ORG_1 + """
            "config":{"validateSignature":"true","wantAssertionsSigned":"true","postBindingResponse":"true",
                      "postBindingAuthnRequest":"true","entityId":"http://kc/realms/axonia",
                      "idpEntityId":"https://idp/acme","signingCertificate":"MIIC-signing-cert",
                      "nameIDPolicyFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress",
                      "axonia.connection":"acme-saml"}}""";

    private static void expectIdpAndOrganizationReads(MockRestServiceServer server, String idpUrl, String idpJson) {
        expectIdpAndOrganizationReads(server, idpUrl, idpJson, ORG_WITH_DOMAIN_JSON);
    }

    private static void expectIdpAndOrganizationReads(MockRestServiceServer server, String idpUrl, String idpJson,
            String organizationSearchJson) {
        server.expect(requestTo(idpUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(idpJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(organizationSearchJson, MediaType.APPLICATION_JSON));
    }

    private static void expectHealthyVerification(MockRestServiceServer server) {
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        expectIdpAndOrganizationReads(server, IDP_ALIAS_URL, HEALTHY_OIDC_IDP_JSON);
    }

    private static final String ORG_1_URL = BASE_URL + "/admin/realms/" + REALM + "/organizations/org-1";

    /**
     * The route step finding the Organization already routing acme.example to {@code alias}, exactly as this write
     * decides it should: one read and no write.
     */
    private static void expectOrganizationAlreadyRouted(MockRestServiceServer server, String orgId, String alias) {
        server.expect(requestTo(BASE_URL + "/admin/realms/" + REALM + "/organizations/" + orgId))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(organizationJson(orgId, "default", routedDomain("acme.example", alias)),
                        MediaType.APPLICATION_JSON));
    }

    /** The route step on an Organization holding {@code orgJson}, which this write changes: a read, then the write. */
    private void expectOrganizationRerouted(MockRestServiceServer server, String orgUrl, String orgJson) {
        server.expect(requestTo(orgUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(orgJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo(orgUrl)).andExpect(method(HttpMethod.PUT)).andExpect(capturingOrganizationDomains())
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
    }

    /** The link pre-check: an empty list means the provider is not linked yet, so the link POST follows. */
    private static void expectNoExistingOrganizationLink(MockRestServiceServer server, String orgLinkUrl) {
        server.expect(requestTo(orgLinkUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
    }

    /** Linking a provider the Organization does not list yet: the read, the bare-alias POST, the MANAGED settings. */
    private static void expectProviderLinked(MockRestServiceServer server, String orgLinkUrl, String alias) {
        expectNoExistingOrganizationLink(server, orgLinkUrl);
        server.expect(requestTo(orgLinkUrl)).andExpect(method(HttpMethod.POST))
                .andExpect(content().string("\"" + alias + "\"")).andRespond(withStatus(HttpStatus.CREATED));
        expectLinkMadeManaged(server, orgLinkUrl, alias);
    }

    /**
     * A link created through the admin API defaults to UNMANAGED, so provisioning writes the settings every link had
     * before Keycloak 26.8 gave it any.
     */
    private static void expectLinkMadeManaged(MockRestServiceServer server, String orgLinkUrl, String alias) {
        server.expect(requestTo(orgLinkUrl + "/" + alias)).andExpect(method(HttpMethod.PUT))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.autoMembership").value(true))
                .andExpect(jsonPath("$.membershipType").value("MANAGED")).andRespond(withStatus(HttpStatus.NO_CONTENT));
    }

    /**
     * {@code ownedAliases} stays on the record's own default (empty), matching what {@code SsoConnectionService.create}
     * passes: most callers of this helper model a first-time create, where no row of ours has claimed the alias yet.
     * The three tests that model a re-upsert of an alias this caller already owns use {@link #ownedSpecFor} instead.
     */
    private static BrokerConnectionSpec specFor(String alias, SsoProtocol protocol, String displayName,
            Map<String, String> providerConfig) {
        return BrokerConnectionSpec.builder().organizationId("default").baseAlias(alias)
                .routes(List.of(new BrokerRoute("acme.example", alias))).protocol(protocol).displayName(displayName)
                .organizationDomains(List.of("acme.example")).provider(genericFor(protocol))
                .providerConfig(providerConfig).build();
    }

    /** Same as {@link #specFor}, but for a re-upsert of an alias this caller already owns. */
    private static BrokerConnectionSpec ownedSpecFor(String alias, SsoProtocol protocol, String displayName,
            Map<String, String> providerConfig) {
        return BrokerConnectionSpec.builder().organizationId("default").baseAlias(alias)
                .routes(List.of(new BrokerRoute("acme.example", alias))).protocol(protocol).displayName(displayName)
                .organizationDomains(List.of("acme.example")).provider(genericFor(protocol))
                .providerConfig(providerConfig).ownedAliases(List.of(alias)).build();
    }

    private static IdpProvider genericFor(SsoProtocol protocol) {
        return protocol == SsoProtocol.SAML ? IdpProvider.GENERIC_SAML : IdpProvider.GENERIC_OIDC;
    }

    private static ConnectionCheckSpec oktaCheckSpec() {
        return ConnectionCheckSpec.builder().organizationId("default").baseAlias("acme-okta")
                .routes(List.of(new BrokerRoute("acme.example", "acme-okta"))).protocol(SsoProtocol.OIDC)
                .provider(IdpProvider.GENERIC_OIDC).build();
    }

    /**
     * The alias already resolves to a live identity provider in the realm - the state both a foreign-alias collision
     * and a legitimate re-upsert of an owned alias start from. Ownership is decided by the caller's
     * {@code ownedAliases}, not by this response, since Keycloak's alias namespace carries no owner.
     */
    private static void givenIdpExists(MockRestServiceServer server, String alias) {
        server.expect(requestTo(BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances/" + alias))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"alias\":\"" + alias + "\"}", MediaType.APPLICATION_JSON));
    }

    /**
     * Confirms every registered expectation was satisfied and nothing else was called. No PUT or POST to the
     * identity-provider endpoints is registered by a refused create, so this fails immediately if the refusal is
     * skipped and the adapter attempts to write over the foreign alias anyway.
     */
    private static void verifyNoIdpWasWritten(MockRestServiceServer server) {
        server.verify();
    }

    /**
     * Confirms every registered expectation was satisfied, including the PUT a legitimate re-upsert must still make.
     */
    private static void verifyIdpWasPut(MockRestServiceServer server) {
        server.verify();
    }

    /**
     * Forbids the organization-create POST. {@link MockRestServiceServer} already fails any request it holds no
     * expectation for, so this registers a zero-count expectation: it never satisfies a request, it documents the
     * prohibition at the call site, and a create attempt fails the test as an unexpected request.
     */
    private static void expectNoOrganizationCreation(MockRestServiceServer server) {
        server.expect(ExpectedCount.never(), requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CONFLICT));
    }

    // SAML connections provision under a different alias (acme-saml), so their mapper/mapper-types URLs differ from
    // the acme-okta constants above. The profile endpoint is realm-scoped, not alias-scoped, so PROFILE_URL is reused.
    private static final String SAML_HEALTHY_MAPPERS_JSON = """
            [
             {"id":"m1","name":"email-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"email","attribute.name":"email"}},
             {"id":"m2","name":"display-name-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"displayName","attribute.name":"name"}},
             {"id":"m3","name":"groups-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"groups","attribute.name":"groups"}}
            ]""";
    private static final String SAML_SUPPORTED_TYPES_JSON = """
            {"saml-user-attribute-idp-mapper":{},"saml-username-idp-mapper":{}}""";

    private static void expectHealthySamlVerification(MockRestServiceServer server, String samlIdpUrl) {
        server.expect(requestTo(samlIdpUrl + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SAML_HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(samlIdpUrl + "/mapper-types")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SAML_SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        expectIdpAndOrganizationReads(server, samlIdpUrl, HEALTHY_SAML_IDP_JSON,
                "[" + defaultOrganization(routedDomain("acme.example", "acme-saml")) + "]");
    }

    private KeycloakGroupsProperties props() {
        return new KeycloakGroupsProperties(BASE_URL, REALM, "svc", "secret");
    }

    private KeycloakIdentityBrokerAdapter adapterOn(RestClient.Builder builder) {
        return new KeycloakIdentityBrokerAdapter(KeycloakAdminClients.on(builder, props()), props());
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<Map<String, String>> CONFIG_TYPE = new TypeReference<>() {
    };

    private final Map<String, Map<String, String>> postedConfigsByAlias = new HashMap<>();

    /** Captures the {@code config} object of whatever identity-provider body a POST or PUT carries, keyed by alias. */
    private RequestMatcher capturingPostedConfig() {
        return request -> {
            var body = JSON.readTree(((MockClientHttpRequest) request).getBodyAsString());
            postedConfigsByAlias.put(body.get("alias").asString(), JSON.convertValue(body.get("config"), CONFIG_TYPE));
        };
    }

    private Map<String, String> postedConfig(String alias) {
        return postedConfigsByAlias.get(alias);
    }

    private static final TypeReference<Map<String, Object>> REPRESENTATION_TYPE = new TypeReference<>() {
    };

    private final List<Map<String, Object>> writtenOrganizations = new ArrayList<>();

    /** Captures every Organization representation a PUT carries, in the order they were written. */
    private RequestMatcher capturingOrganizationDomains() {
        return request -> writtenOrganizations
                .add(JSON.readValue(((MockClientHttpRequest) request).getBodyAsString(), REPRESENTATION_TYPE));
    }

    /** The domains, and what each routes to, of the one Organization write this call made. */
    private List<OrganizationDomain> writtenDomains() {
        assertThat(writtenOrganizations).hasSize(1);
        return OrganizationDomain.of(writtenOrganizations.getFirst());
    }

    /** The provider configuration no longer carries routing: Keycloak 26.8 reads it off the Organization's domains. */
    private void assertCarriesNoRoutingKeys(String alias) {
        assertThat(postedConfig(alias)).doesNotContainKeys("kc.org.domain",
                "kc.org.broker.redirect.mode.email-matches");
    }

    // -------------------------------------------------------------------------
    // upsertConnection - create path (org absent, idp absent)
    // -------------------------------------------------------------------------

    @Test
    void upsertCreatesOrganisationAndIdentityProviderViaAdminApi() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        // 1. service-account token
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // 2. idp get - not found (exchange path; no error thrown). Checked before the organization is touched,
        // so a refused create has no organization side effect.
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // 3. org search - empty (no existing org)
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // 4. org create - Keycloak returns Location header with new org id
        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON)).andRespond(withStatus(HttpStatus.CREATED)
                        .header("Location", BASE_URL + "/admin/realms/" + REALM + "/organizations/org-1"));

        // 5. idp create - assert correct providerId for OIDC
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.providerId").value("oidc")).andExpect(jsonPath("$.alias").value("acme-okta"))
                .andExpect(jsonPath("$.enabled").value(false)).andExpect(jsonPath("$.trustEmail").value(true))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 6. mapper reconciliation reads current mappers first - none exist yet
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // 7-10. attribute mappers (email, name, groups, picture)
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("groups-importer"))
                .andExpect(jsonPath("$.identityProviderMapper").value("oidc-user-attribute-idp-mapper"))
                .andExpect(jsonPath("$.config['user.attribute']").value("groups"))
                .andExpect(jsonPath("$.config.claim").value("groups"))
                .andExpect(jsonPath("$.config.syncMode").value("IMPORT")).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("picture-importer"))
                .andExpect(jsonPath("$.identityProviderMapper").value("oidc-user-attribute-idp-mapper"))
                .andExpect(jsonPath("$.config.claim").value("picture"))
                .andExpect(jsonPath("$.config['user.attribute']").value("picture"))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 11. link idp to organisation - the body carries the bare alias, never the object form {"alias":...},
        // and the link is then made MANAGED
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");

        // 12. route the organization's domain to the provider, now that it is linked. The full representation is
        // written back, so the organization keeps its name and alias.
        server.expect(requestTo(ORG_1_URL)).andExpect(method(HttpMethod.GET)).andRespond(
                withSuccess(defaultOrganization(unroutedDomain("acme.example")), MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_1_URL)).andExpect(method(HttpMethod.PUT))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.alias").value("default")).andExpect(jsonPath("$.domains.length()").value(1))
                .andExpect(jsonPath("$.domains[0].name").value("acme.example"))
                .andExpect(jsonPath("$.domains[0].identityProviderAlias").value("acme-okta"))
                .andExpect(jsonPath("$.domains[0].autoRedirect").value(true))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // 13-17. post-provisioning verification
        expectHealthyVerification(server);
        expectProviderEnabled(server, IDP_ALIAS_URL);

        // when
        adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme")));

        // then
        server.verify();
    }

    /**
     * The domain a route provisions is that route's own - never the organization's whole domain list, and never that
     * list's first entry - and since Keycloak 26.8 it is the Organization's domain that names the provider, not the
     * provider that names the domain.
     */
    @Test
    void upsertConnection_routesEachRoutesOwnDomainToItsProvider() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        var alias = "org1-acme";
        var orgSearchUrl = BASE_URL + "/admin/realms/" + REALM + "/organizations?q=alias:org1";
        var orgUrl = BASE_URL + "/admin/realms/" + REALM + "/organizations/org1-id";
        var idpUrl = BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances/" + alias;
        var idpBaseUrl = BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances";
        var mappersUrl = idpUrl + "/mappers";
        var mapperTypesUrl = idpUrl + "/mapper-types";
        var orgLinkUrl = orgUrl + "/identity-providers";
        // organizationDomains carries a SECOND domain ("other.example") the connection's own route does not
        // route, so a domain-sourcing bug that bound the organization's domain list - or its first entry -
        // instead of the route's own domain would route "other.example" (or leave "acme.example" unrouted)
        // below, rather than being indistinguishable from the correct value.
        var orgJson = organizationJson("org1-id", "org1", unroutedDomain("other.example"),
                unroutedDomain("acme.example"));
        var routedOrgJson = organizationJson("org1-id", "org1", unroutedDomain("other.example"),
                routedDomain("acme.example", alias));
        var healthyIdpJson = "{\"alias\":\"" + alias + "\",\"organizationLinks\":[{\"organizationId\":\"org1-id\","
                + "\"autoMembership\":true,\"membershipType\":\"MANAGED\"}],\"config\":{" + OIDC_ENDPOINT_KEYS
                + "\"axonia.connection\":\"" + alias + "\"}}";

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrl)).andExpect(method(HttpMethod.GET)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(orgSearchUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + orgJson + "]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpBaseUrl)).andExpect(method(HttpMethod.POST)).andExpect(capturingPostedConfig())
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(mappersUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(mappersUrl)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(mappersUrl)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(mappersUrl)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(mappersUrl)).andRespond(withStatus(HttpStatus.CREATED));
        expectProviderLinked(server, orgLinkUrl, alias);
        expectOrganizationRerouted(server, orgUrl, orgJson);
        server.expect(requestTo(mappersUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(mapperTypesUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(healthyIdpJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo(orgSearchUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + routedOrgJson + "]", MediaType.APPLICATION_JSON));
        expectProviderEnabled(server, idpUrl);

        // when
        adapter.upsertConnection(BrokerConnectionSpec.builder().organizationId("org1").baseAlias(alias)
                .routes(List.of(new BrokerRoute("acme.example", alias)))
                .organizationDomains(List.of("other.example", "acme.example")).protocol(SsoProtocol.OIDC)
                .displayName("Acme").provider(IdpProvider.GENERIC_OIDC)
                .providerConfig(Map.of("issuer", "https://idp.acme.example")).ownedAliases(List.of(alias)).build());

        // then
        assertCarriesNoRoutingKeys(alias);
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain("other.example", false, null, false),
                new OrganizationDomain("acme.example", false, alias, true));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // removeConnection - delete path
    // -------------------------------------------------------------------------

    @Test
    void removeConnectionDeletesIdentityProviderFromAdminApi() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        adapter.removeConnection("default", List.of("acme-okta"));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // removeConnection - 404 no-op path
    // -------------------------------------------------------------------------

    @Test
    void removeConnectionIsNoOpWhenIdpAbsent() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        server.expect(requestTo(BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances/gone-alias"))
                .andExpect(method(HttpMethod.DELETE)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        // then
        assertDoesNotThrow(() -> adapter.removeConnection("default", List.of("gone-alias")));

        server.verify();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - update path (idp already exists → PUT)
    // -------------------------------------------------------------------------

    @Test
    void upsertUpdatesExistingIdentityProviderViaPut() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        // 1. token
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // 2. idp GET - returns 200 (exists), checked before the organization lookup
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"alias\":\"acme-okta\"}", MediaType.APPLICATION_JSON));

        // 3. org search - returns existing org (alias field required for exact-match filter)
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));

        // 4. idp PUT - update path must be hit
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.providerId").value("oidc")).andRespond(withStatus(HttpStatus.NO_CONTENT));

        // 5. mapper reconciliation reads current mappers first - none exist yet
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // 6-9. mappers
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));

        // 10. org link
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // 11-13. post-provisioning verification
        expectHealthyVerification(server);

        // when
        adapter.upsertConnection(
                ownedSpecFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme")));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // rerouteConnection - the credential-less write
    // -------------------------------------------------------------------------

    /**
     * A stored representation carrying a literal secret.
     *
     * <p>
     * Deliberately not the shape a real Keycloak returns: {@code IdentityProviderResource} strips secrets on read, so a
     * live GET answers {@code **********} and the stored value is restored on the way back in. What this fixture pins
     * is therefore narrower than it looks - that the adapter carries the configuration map across rather than
     * rebuilding it - and it cannot see Keycloak's masking contract changing. The assertion that a real credential
     * still authenticates after a reroute is
     * {@code BrokerLoginIntegrationTest.anOidcBrokerStillAuthenticatesAfterACredentiallessReroute}, which signs a
     * member in through a live broker afterwards.
     */
    private static final String STORED_IDP_JSON = """
            {"alias":"acme-okta","providerId":"oidc","displayName":"Acme Okta",
             "config":{"issuer":"https://okta/acme","clientId":"cid","clientSecret":"the-stored-secret",
                       "axonia.connection":"acme-okta"}}""";

    /**
     * The same provider as {@link #STORED_IDP_JSON}, read back the way a live Keycloak actually answers: the secret
     * replaced by {@code ComponentRepresentation.SECRET_VALUE}. Writing this back to the same alias restores the stored
     * value, which is why a re-point works; copying it onto a new one stores the mask itself.
     */
    private static final String MASKED_IDP_JSON = """
            {"alias":"acme-okta","providerId":"oidc","displayName":"Acme Okta",
             "config":{"issuer":"https://okta/acme","clientId":"cid","clientSecret":"**********",
                       "axonia.connection":"acme-okta"}}""";

    private static BrokerRerouteSpec rerouteSpec(List<BrokerRoute> routes, List<String> retired) {
        return rerouteSpecBuilder(routes, retired).build();
    }

    private static BrokerRerouteSpec.BrokerRerouteSpecBuilder rerouteSpecBuilder(List<BrokerRoute> routes,
            List<String> retired) {
        return BrokerRerouteSpec.builder().organizationId("default").baseAlias("acme-okta").routes(routes)
                .retiredAliases(retired).organizationDomains(List.of("acme.example")).ownedAliases(List.of("acme-okta"))
                .protocol(SsoProtocol.OIDC).provider(IdpProvider.OKTA).displayName("Acme Renamed");
    }

    /** The provider a customer has already declared a succession on, as Keycloak holds it. */
    private static final String SUCCEEDING_IDP_JSON = """
            {"alias":"acme-okta","providerId":"oidc","displayName":"Acme Okta",
             "config":{"issuer":"https://okta/acme","clientId":"cid","clientSecret":"the-stored-secret",
                       "axonia.connection":"acme-okta","axonia.succeeds":"acme-legacy",
                       "axonia.succeeds.until":"2026-12-01T00:00:00Z","axonia.succeeds.domain":"old.example"}}""";

    private static final Instant WINDOW_END = Instant.parse("2026-12-01T00:00:00Z");

    /**
     * Declaring a succession is a credential-less write: the console holds no client secret, so it can only reach
     * Keycloak through this path. An upsert would compose the provider from an empty configuration and take the
     * customer's stored secret out of the realm on the way.
     */
    @Test
    void rerouteWritesTheSuccessionTheConnectionDeclares() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(STORED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT)).andExpect(capturingPostedConfig())
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectCurrentMappers(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // when
        adapter.rerouteConnection(
                rerouteSpecBuilder(List.of(new BrokerRoute("acme.example", "acme-okta", "old.example")), List.of())
                        .succeedsBaseAlias("acme-legacy").successionUntil(WINDOW_END).build());

        // then - and the credential is still there, which is the whole reason this path exists
        assertThat(postedConfig("acme-okta")).containsEntry("axonia.succeeds", "acme-legacy")
                .containsEntry("axonia.succeeds.until", WINDOW_END.toString())
                .containsEntry("axonia.succeeds.domain", "old.example")
                .containsEntry("clientSecret", "the-stored-secret");
        server.verify();
    }

    /**
     * The dangerous direction. A window a customer closed has to leave Keycloak, and this write reads the stored
     * configuration back rather than composing one, so keys that are merely not written stay exactly where they were -
     * the relaxation running on after the decision that authorised it ended.
     */
    @Test
    void rerouteTakesASuccessionOffAProviderWhoseConnectionDeclaresNone() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUCCEEDING_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT)).andExpect(capturingPostedConfig())
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectCurrentMappers(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // when - an ordinary save, carrying no succession
        adapter.rerouteConnection(rerouteSpec(List.of(new BrokerRoute("acme.example", "acme-okta")), List.of()));

        // then
        assertThat(postedConfig("acme-okta")).doesNotContainKey("axonia.succeeds")
                .doesNotContainKey("axonia.succeeds.until").doesNotContainKey("axonia.succeeds.domain")
                .containsEntry("clientSecret", "the-stored-secret");
        server.verify();
    }

    /**
     * That the configuration map is carried across rather than rebuilt. A rebuild would send Keycloak a body with no
     * credential key at all, which is a different failure from sending back the mask, and this is the one of the two
     * that a stubbed transport can see.
     */
    @Test
    void rerouteCarriesTheStoredConfigurationAcrossRatherThanRebuildingIt() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(STORED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT)).andExpect(capturingPostedConfig())
                .andExpect(jsonPath("$.displayName").value("Acme Renamed"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectCurrentMappers(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // when
        adapter.rerouteConnection(rerouteSpec(List.of(new BrokerRoute("acme.example", "acme-okta")), List.of()));

        // then
        assertThat(postedConfig("acme-okta")).containsEntry("clientSecret", "the-stored-secret").containsEntry("issuer",
                "https://okta/acme");
        assertCarriesNoRoutingKeys("acme-okta");
        server.verify();
    }

    /**
     * A connection that declares nothing routes nobody, so the domain bound to its provider has to come unbound. Since
     * Keycloak 26.8 that binding lives on the Organization's domain, so it is the Organization that is rewritten; the
     * domain itself stays, because other connections may still need it.
     */
    @Test
    void rerouteUnbindsTheDomainOfAProviderLeftWithNoRoute() {

        // given - the provider is already linked as MANAGED, so linking it again writes nothing
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_OIDC_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT)).andExpect(capturingPostedConfig())
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectCurrentMappers(server);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + HEALTHY_OIDC_IDP_JSON + "]", MediaType.APPLICATION_JSON));
        expectOrganizationRerouted(server, ORG_1_URL, defaultOrganization(routedDomain("acme.example", "acme-okta")));

        // when
        adapter.rerouteConnection(rerouteSpec(List.of(), List.of()));

        // then
        assertThat(postedConfig("acme-okta")).containsEntry(KeycloakIdentityBrokerAdapter.CONNECTION_KEY, "acme-okta");
        assertCarriesNoRoutingKeys("acme-okta");
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain("acme.example", false, null, false));
        server.verify();
    }

    /**
     * A SAML connection saved without its metadata, which is the ordinary way the console starts one:
     * {@code SsoConnectionService.create} returns before calling the broker, so no provider exists yet. Renaming it has
     * to work, and used to answer 404 with an instruction to supply credentials for a connection whose whole point is
     * that it has none.
     */
    @Test
    void rerouteDoesNothingForAConnectionThatWasNeverBrokered() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        expectNoOrganizationCreation(server);

        // then
        assertDoesNotThrow(() -> adapter.rerouteConnection(rerouteSpec(List.of(), List.of())));
        server.verify();
    }

    /**
     * Keycloak refusing the service-account token on the provider read is a failed rename, never a connection that was
     * never brokered: read as absence, the reroute quietly wrote nothing and the caller saved the new name as though
     * Keycloak carried it. The interceptor drops the refused token, so the next call mints a fresh one.
     */
    @Test
    void aRefusedProviderReadFailsTheRerouteAndTheNextCallMintsAFreshToken() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // when
        var refused = catchThrowable(() -> adapter.rerouteConnection(rerouteSpec(List.of(), List.of())));
        var retried = catchThrowable(() -> adapter.rerouteConnection(rerouteSpec(List.of(), List.of())));

        // then
        server.verify();
        assertThat(refused).isInstanceOf(HttpClientErrorException.Unauthorized.class);
        assertThat(retried).isNull();
    }

    /**
     * The whole of roadmap 0077: a second domain no longer needs a credential, because the credential was never the
     * caller's to supply. Keycloak holds it, on the alias being copied, and every provider of one connection is that
     * same provider serving a different domain.
     *
     * <p>
     * The assertions that matter are on the bodies: the customer's stored client secret is carried across untouched,
     * the Organization routes the new domain to the new provider rather than to the source, and the new provider
     * carries the connection marker {@code SiblingAliases} reads - without which a member crossing between the two
     * domains arrives as a stranger, which is the failure this whole capability exists to let a customer avoid.
     */
    @Test
    void rerouteCreatesASecondDomainsProviderByCopyingTheConnectionsOwn() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(STORED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST)).andExpect(capturingPostedConfig())
                .andExpect(jsonPath("$.alias").value("acme-okta-second"))
                .andExpect(jsonPath("$.displayName").value("Acme Renamed")).andRespond(withStatus(HttpStatus.CREATED));
        expectMappersCreatedOn(server, DERIVED_MAPPERS_URL);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta-second");
        expectOrganizationRerouted(server, ORG_1_URL, defaultOrganization(routedDomain("acme.example", "acme-okta")));

        expectProviderEnabled(server, DERIVED_ALIAS_URL);

        // when
        adapter.rerouteConnection(secondDomainOnlySpec());

        // then
        assertThat(postedConfig("acme-okta-second")).containsEntry("clientSecret", "the-stored-secret")
                .containsEntry("issuer", "https://okta/acme")
                .containsEntry(KeycloakIdentityBrokerAdapter.CONNECTION_KEY, "acme-okta");
        assertCarriesNoRoutingKeys("acme-okta-second");
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain("acme.example", false, null, false),
                new OrganizationDomain("second.example", false, "acme-okta-second", true));
        server.verify();
    }

    /** A connection whose only route is now a second domain, served by an alias that does not exist yet. */
    private static BrokerRerouteSpec secondDomainOnlySpec() {
        return rerouteSpecBuilder(List.of(new BrokerRoute("second.example", "acme-okta-second")), List.of())
                .organizationDomains(List.of("acme.example", "second.example")).build();
    }

    /**
     * The provider a new domain gets carries the importers provisioning writes today, whatever the connection's own
     * provider was saved with.
     */
    @Test
    void rerouteWritesCurrentMappersOntoTheProviderItCreates() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(STORED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(DERIVED_MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(DERIVED_MAPPERS_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.name").value("email-importer"))
                .andExpect(jsonPath("$.identityProviderAlias").value("acme-okta-second"))
                .andExpect(jsonPath("$.identityProviderMapper").value("oidc-user-attribute-idp-mapper"))
                .andExpect(jsonPath("$.config.claim").value("email")).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(DERIVED_MAPPERS_URL)).andExpect(jsonPath("$.name").value("display-name-importer"))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(DERIVED_MAPPERS_URL)).andExpect(jsonPath("$.name").value("groups-importer"))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(DERIVED_MAPPERS_URL)).andExpect(jsonPath("$.name").value("picture-importer"))
                .andRespond(withStatus(HttpStatus.CREATED));
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta-second");
        expectOrganizationRerouted(server, ORG_1_URL, defaultOrganization(routedDomain("acme.example", "acme-okta")));

        expectProviderEnabled(server, DERIVED_ALIAS_URL);

        // when
        adapter.rerouteConnection(secondDomainOnlySpec());

        // then
        server.verify();
    }

    /**
     * The refusal that survives, and the only one this operation still has to make. A connection with no provider under
     * its base alias has nothing to copy, so there is no configuration anywhere that could serve the route.
     *
     * <p>
     * What it must never say is the derived alias, which is an internal name nobody outside Keycloak has seen. The
     * message names the act available to the administrator instead: save the connection with its credentials.
     */
    @Test
    void rerouteRefusesWhenTheConnectionHasNoProviderToCopy() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        expectNoOrganizationCreation(server);

        // then
        assertThatThrownBy(() -> adapter.rerouteConnection(
                rerouteSpec(List.of(new BrokerRoute("second.example", "acme-okta-second")), List.of())))
                .isInstanceOf(ValidationException.class).hasMessageContaining("no identity provider yet")
                .hasMessageNotContaining("acme-okta-second").hasMessageNotContaining("alias");
    }

    /**
     * The credential that really is needed, and the only place it still is.
     *
     * <p>
     * Keycloak answers {@code **********} for a stored secret and restores the real one only when the mask is written
     * back to the same provider, so a copy would carry the mask into a brand new provider and store it as the
     * credential. Every sign-in routed there would then fail the back-channel token call while the console reported a
     * healthy route, which is worse than the refusal. {@code AliasLinkingProbeTest.createAlias} measured exactly this
     * against a real Keycloak and had to substitute the committed realm's secret to get a working clone.
     *
     * <p>
     * Nothing is written: the mask is found while deciding what to copy from, before the organization is even read.
     */
    @Test
    void rerouteRefusesToCopyAProviderWhoseSecretIsMasked() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(MASKED_IDP_JSON, MediaType.APPLICATION_JSON));
        expectNoOrganizationCreation(server);

        // then
        assertThatThrownBy(() -> adapter.rerouteConnection(
                rerouteSpec(List.of(new BrokerRoute("second.example", "acme-okta-second")), List.of())))
                .isInstanceOf(ValidationException.class).hasMessageContaining("cannot be read back")
                .hasMessageNotContaining("acme-okta-second");
        server.verify();
    }

    /**
     * A masked secret stops a copy, never a re-point. Writing the mask back to the alias it came from is what preserves
     * the credential, so a connection whose domains merely move around must not be refused for carrying one.
     */
    @Test
    void rerouteRepointsAProviderWhoseSecretIsMasked() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(MASKED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT)).andExpect(capturingPostedConfig())
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectCurrentMappers(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // when
        adapter.rerouteConnection(rerouteSpec(List.of(new BrokerRoute("acme.example", "acme-okta")), List.of()));

        // then
        assertThat(postedConfig("acme-okta")).containsEntry("clientSecret", "**********");
        server.verify();
    }

    /**
     * A create that succeeded inside a call that then failed is deleted again, and this is what stops a failed attempt
     * wedging the domain forever.
     *
     * <p>
     * The caller's transaction rolls back, so the {@code sso_connection_domain} row naming the new alias is gone and
     * the next attempt no longer lists it in {@code ownedAliases}. Left standing, the provider would then be somebody
     * else's as far as {@link KeycloakProviderReroute#owned} can tell, and every retry would answer
     * {@code sso_alias_in_use}. Only an alias that resolved to nothing when this call started is ever deleted, so no
     * {@code federated_identity} row anybody holds can be destroyed by it.
     */
    @Test
    void rerouteDeletesAProviderItCreatedWhenALaterWriteFails() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectCreateThenFailingPut(server);
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // then
        assertThatThrownBy(() -> adapter
                .rerouteConnection(rerouteSpec(List.of(new BrokerRoute("second.example", "acme-okta-second"),
                        new BrokerRoute("acme.example", "acme-okta")), List.of())))
                .isInstanceOf(RestClientException.class);
        server.verify();
    }

    /**
     * The one alias cleanup must never touch: one this call did not create.
     *
     * <p>
     * A 409 on the create means somebody claimed the alias between this call's read and its write. That provider is
     * theirs, it may already carry {@code federated_identity} rows, and deleting it to tidy up after a failure that was
     * never ours would sign those members out of an account they cannot get back. So the alias is recorded as ours only
     * once the POST has actually succeeded, and a failed create leaves nothing behind to discard.
     */
    @Test
    void rerouteDeletesNothingWhenTheCreateItselfLosesTheAlias() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(STORED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(ExpectedCount.never(), requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // then
        assertThatThrownBy(() -> adapter.rerouteConnection(
                rerouteSpec(List.of(new BrokerRoute("second.example", "acme-okta-second")), List.of())))
                .isInstanceOf(RestClientException.class);
        server.verify();
    }

    /**
     * A cleanup that fails itself is logged and swallowed, because the exception the administrator has to read is the
     * one that brought us here, not the one raised trying to tidy up after it.
     */
    @Test
    void rerouteReportsAFailedCleanupWithoutMaskingTheFailureThatCausedIt() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectCreateThenFailingPut(server);
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        // then
        assertThatThrownBy(() -> adapter
                .rerouteConnection(rerouteSpec(List.of(new BrokerRoute("second.example", "acme-okta-second"),
                        new BrokerRoute("acme.example", "acme-okta")), List.of())))
                .isInstanceOf(RestClientException.class);
        server.verify();
    }

    /**
     * A connection whose second domain is created while its first is re-pointed: the create comes first so that the
     * failing write after it is the one that proves the cleanup runs, and the base alias is read once and reused as
     * both the write target and the copy source.
     */
    private void expectCreateThenFailingPut(MockRestServiceServer server) {

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(STORED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        expectMappersCreatedOn(server, DERIVED_MAPPERS_URL);
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
    }

    /** The four mappers {@link #HEALTHY_MAPPERS_JSON} holds, posted onto a provider that has none. */
    private static void expectCurrentMappers(MockRestServiceServer server) {
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
    }

    private static void expectProviderEnabled(MockRestServiceServer server, String idpUrl) {
        server.expect(requestTo(idpUrl)).andExpect(method(HttpMethod.PUT)).andExpect(jsonPath("$.enabled").value(true))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
    }

    private static void expectMappersCreatedOn(MockRestServiceServer server, String mappersUrl) {

        server.expect(requestTo(mappersUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        for (var i = 0; i < 4; i++) {
            server.expect(requestTo(mappersUrl)).andExpect(method(HttpMethod.POST))
                    .andRespond(withStatus(HttpStatus.CREATED));
        }
    }

    /** The alias namespace is Keycloak's, so a provider that exists is not evidence that this caller owns it. */
    @Test
    void rerouteRefusesAnAliasTheCallerDoesNotOwn() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"alias\":\"acme-okta\"}", MediaType.APPLICATION_JSON));
        expectNoOrganizationCreation(server);

        // then
        assertThatThrownBy(() -> adapter.rerouteConnection(BrokerRerouteSpec.builder().organizationId("default")
                .baseAlias("acme-okta").displayName("Acme Renamed").build())).isInstanceOf(ConflictException.class)
                .hasMessageContaining("already in use");
    }

    /**
     * A domain taken off the connection has its provider deleted, exactly as an upsert would - and the domain is
     * unbound from that provider first, because the retired alias is one this connection gives up and so one whose
     * bindings it decides.
     */
    @Test
    void rerouteUnbindsAndThenDeletesARetiredAlias() {

        // given - the organization still routes acme.example to the alias being retired
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(STORED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectCurrentMappers(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationRerouted(server, ORG_1_URL,
                defaultOrganization(routedDomain("acme.example", "acme-okta-old")));
        server.expect(requestTo(BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances/acme-okta-old"))
                .andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        adapter.rerouteConnection(rerouteSpec(List.of(), List.of("acme-okta-old")));

        // then
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain("acme.example", false, null, false));
        server.verify();
    }

    /**
     * The route step is part of the write, so a failure there discards the provider this call created, exactly as a
     * failed provider write does: the caller's transaction rolls back, and a provider left standing under the new alias
     * would wedge every retry on {@code sso_alias_in_use}.
     */
    @Test
    void rerouteDeletesAProviderItCreatedWhenRoutingTheOrganizationFails() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(STORED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        expectMappersCreatedOn(server, DERIVED_MAPPERS_URL);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta-second");
        server.expect(requestTo(ORG_1_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                defaultOrganization(routedDomain("acme.example", "acme-okta")), MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_1_URL)).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
        server.expect(requestTo(DERIVED_ALIAS_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // then
        assertThatThrownBy(() -> adapter.rerouteConnection(secondDomainOnlySpec()))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
        server.verify();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - refuses to overwrite an alias the caller does not own
    // -------------------------------------------------------------------------

    /**
     * The alias namespace is Keycloak's, not axonia's, so "it exists" never means "it is ours". A create whose alias
     * already exists in the realm is refused rather than turned into an update: the row that owns that alias may belong
     * to another Organization, and PUTting over it would repoint their users' sign-in at this caller's IdP while
     * leaving their federated identity links intact.
     */
    @Test
    void aCreateWhoseAliasAlreadyExistsInTheRealmIsRefused() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, "okta");

        // when / then - the refusal is checked before the organization is ever touched, so no organization search,
        // create or reconcile call is registered here: any attempt at one, or at writing the identity provider,
        // fails the mock immediately with an assertion error rather than a ConflictException, so this would also
        // catch the refusal being skipped or the ensure-then-refuse ordering regressing.
        assertThatThrownBy(() -> adapter.upsertConnection(globexCreateOverOkta())).isInstanceOf(ConflictException.class)
                .hasMessageContaining("already in use");

        verifyNoIdpWasWritten(server);
    }

    /**
     * Keycloak refusing the service-account token on the ownership read is a failed call, never an alias nobody holds:
     * read as absence, the create went on to touch the organization and POST over an alias that may be another
     * tenant's. The interceptor drops the refused token, so the next call mints a fresh one.
     */
    @Test
    void aRefusedOwnershipReadFailsTheUpsertAndTheNextCallMintsAFreshToken() {

        // given - no organization call or provider write is registered, so reaching one fails the mock
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL + "/okta")).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, "okta");

        // when
        var refused = catchThrowable(() -> adapter.upsertConnection(globexCreateOverOkta()));
        var retried = catchThrowable(() -> adapter.upsertConnection(globexCreateOverOkta()));

        // then
        server.verify();
        assertThat(refused).isInstanceOf(HttpClientErrorException.Unauthorized.class);
        assertThat(retried).isInstanceOf(ConflictException.class);
    }

    private static BrokerConnectionSpec globexCreateOverOkta() {
        return BrokerConnectionSpec.builder().organizationId("globex").baseAlias("okta")
                .routes(List.of(new BrokerRoute("globex.example", "okta"))).protocol(SsoProtocol.OIDC)
                .displayName("Okta").organizationDomains(List.of("globex.example")).provider(IdpProvider.GENERIC_OIDC)
                .providerConfig(Map.of("issuer", "https://globex.okta.com")).ownedAliases(List.of()).build();
    }

    /** An update of a connection axonia's own row names keeps working: that is the only legitimate PUT. */
    @Test
    void anUpdateOfAnAliasWeOwnStillUpserts() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        var acmeOrgSearchUrl = BASE_URL + "/admin/realms/" + REALM + "/organizations?q=alias:acme";

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, "acme-okta");
        server.expect(requestTo(acmeOrgSearchUrl)).andExpect(method(HttpMethod.GET)).andRespond(
                withSuccess("[{\"id\":\"org-1\",\"name\":\"acme\",\"alias\":\"acme\"}]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));

        // already linked as MANAGED and already routed, so neither the link nor the organization is written
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + HEALTHY_OIDC_IDP_JSON + "]", MediaType.APPLICATION_JSON));
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // post-provisioning verification, including its own organization-domains read
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_OIDC_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(acmeOrgSearchUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "[" + organizationJson("org-1", "acme", routedDomain("acme.example", "acme-okta")) + "]",
                        MediaType.APPLICATION_JSON));

        // when
        adapter.upsertConnection(BrokerConnectionSpec.builder().organizationId("acme").baseAlias("acme-okta")
                .routes(List.of(new BrokerRoute("acme.example", "acme-okta"))).protocol(SsoProtocol.OIDC)
                .displayName("Okta").organizationDomains(List.of("acme.example")).provider(IdpProvider.GENERIC_OIDC)
                .providerConfig(Map.of("issuer", "https://acme.okta.com")).ownedAliases(List.of("acme-okta")).build());

        // then
        verifyIdpWasPut(server);
    }

    /**
     * The row-based ownership check must not be confused with a shape-based one. This alias is bare ("okta", not
     * "acme-okta") - the shape every connection created before organization-id prefixing still carries, since renaming
     * a legacy alias would orphan its {@code federated_identity} links and sign every user of that connection out for
     * good. A future "hardening" that additionally required {@code alias.startsWith(organizationId + "-")} would refuse
     * this legitimate update and lock every pre-Task-1 tenant out of its own SSO configuration. Ownership here comes
     * only from the caller-supplied {@code ownedAliases} list - which {@code SsoConnectionService.update} fills from a
     * database row lookup, not from the alias's shape - so the PUT must still happen.
     */
    @Test
    void anUpdateOfALegacyBareAliasWeOwnStillUpserts() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        var acmeOrgSearchUrl = BASE_URL + "/admin/realms/" + REALM + "/organizations?q=alias:acme";
        var bareIdpUrl = BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances/okta";
        var bareMappersUrl = bareIdpUrl + "/mappers";
        var bareMapperTypesUrl = bareIdpUrl + "/mapper-types";
        var healthyBareIdpJson = "{\"alias\":\"okta\"," + MANAGED_LINK_TO_ORG_1 + "\"config\":{" + OIDC_ENDPOINT_KEYS
                + "\"axonia.connection\":\"okta\"}}";

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, "okta");
        server.expect(requestTo(acmeOrgSearchUrl)).andExpect(method(HttpMethod.GET)).andRespond(
                withSuccess("[{\"id\":\"org-1\",\"name\":\"acme\",\"alias\":\"acme\"}]", MediaType.APPLICATION_JSON));

        server.expect(requestTo(bareIdpUrl)).andExpect(method(HttpMethod.PUT))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        server.expect(requestTo(bareMappersUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));

        expectProviderLinked(server, ORG_LINK_URL, "okta");
        expectOrganizationAlreadyRouted(server, "org-1", "okta");

        // post-provisioning verification, including its own organization-domains read
        server.expect(requestTo(bareMappersUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(bareMapperTypesUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(bareIdpUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(healthyBareIdpJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo(acmeOrgSearchUrl)).andExpect(method(HttpMethod.GET)).andRespond(
                withSuccess("[" + organizationJson("org-1", "acme", routedDomain("acme.example", "okta")) + "]",
                        MediaType.APPLICATION_JSON));

        // when
        adapter.upsertConnection(BrokerConnectionSpec.builder().organizationId("acme").baseAlias("okta")
                .routes(List.of(new BrokerRoute("acme.example", "okta"))).protocol(SsoProtocol.OIDC).displayName("Okta")
                .organizationDomains(List.of("acme.example")).provider(IdpProvider.GENERIC_OIDC)
                .providerConfig(Map.of("issuer", "https://acme.okta.com")).ownedAliases(List.of("okta")).build());

        // then - the PUT above was actually registered and consumed; a shape-based check would have thrown
        // ConflictException before ever reaching it.
        verifyIdpWasPut(server);
    }

    // -------------------------------------------------------------------------
    // removeConnection - unexpected status → RestClientException
    // -------------------------------------------------------------------------

    @Test
    void removeConnectionThrowsOnUnexpectedStatus() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        // then
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.client.RestClientException.class,
                () -> adapter.removeConnection("default", List.of("acme-okta")));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // createOrganization - null Location header → IllegalStateException
    // -------------------------------------------------------------------------

    @Test
    void createOrganizationThrowsWhenLocationHeaderAbsent() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        // idp get - not found, checked before the organization
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        // org search - empty (no existing org) → will try to create
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        // org create - 201 but NO Location header
        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));

        // then
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> adapter.upsertConnection(specFor("acme-okta", SsoProtocol.OIDC, "Acme", Map.of())));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // postMapper - unexpected status → RestClientException
    // -------------------------------------------------------------------------

    @Test
    void postMapperThrowsOnUnexpectedStatus() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        // mapper POST returns 500 - must throw, not be silently ignored, after deleting the provider just created
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // then
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.client.RestClientException.class,
                () -> adapter.upsertConnection(specFor("acme-okta", SsoProtocol.OIDC, "Acme", Map.of())));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - SAML path uses saml-* mapper types
    // -------------------------------------------------------------------------

    @Test
    void upsertSamlConnectionUsesSamlMapperTypes() {

        // given
        var samlAlias = "acme-saml";
        var samlIdpUrl = BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances/" + samlAlias;
        var samlMappersUrl = samlIdpUrl + "/mappers";
        var samlOrgSearchUrl = BASE_URL + "/admin/realms/" + REALM + "/organizations?q=alias:default";

        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        // 1. token
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // 2. idp GET - not found
        server.expect(requestTo(samlIdpUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // 3. org search - returns existing org (alias field required for exact-match filter)
        server.expect(requestTo(samlOrgSearchUrl)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));

        // 4. idp POST - SAML providerId
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.providerId").value("saml")).andRespond(withStatus(HttpStatus.CREATED));

        // 5. mapper reconciliation reads current mappers first - none exist yet
        server.expect(requestTo(samlMappersUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // 6. email mapper - must use saml-user-attribute-idp-mapper
        server.expect(requestTo(samlMappersUrl)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.identityProviderMapper").value("saml-user-attribute-idp-mapper"))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 7. name mapper - must use saml-user-attribute-idp-mapper
        server.expect(requestTo(samlMappersUrl)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.identityProviderMapper").value("saml-user-attribute-idp-mapper"))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 8. groups mapper - must use saml-user-attribute-idp-mapper
        server.expect(requestTo(samlMappersUrl)).andExpect(jsonPath("$.name").value("groups-importer"))
                .andExpect(jsonPath("$.identityProviderMapper").value("saml-user-attribute-idp-mapper"))
                .andExpect(jsonPath("$.config['user.attribute']").value("groups"))
                .andExpect(jsonPath("$.config['attribute.name']").value("groups"))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 9. org link, then the organization's domain routed to the SAML provider
        expectProviderLinked(server, ORG_LINK_URL, samlAlias);
        expectOrganizationAlreadyRouted(server, "org-1", samlAlias);

        // 10-14. post-provisioning verification
        expectHealthySamlVerification(server, samlIdpUrl);
        expectProviderEnabled(server, samlIdpUrl);

        // when
        adapter.upsertConnection(specFor(samlAlias, SsoProtocol.SAML, "Acme SAML",
                Map.of("singleSignOnServiceUrl", "https://idp/saml")));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - SAML attribute mappers read an assertion attribute, not a claim
    // -------------------------------------------------------------------------

    @Test
    void samlAttributeMappersUseAttributeNameKeyNotClaim() {

        // given
        var samlAlias = "acme-saml";
        var samlIdpUrl = BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances/" + samlAlias;
        var samlMappersUrl = samlIdpUrl + "/mappers";

        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(samlIdpUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(samlMappersUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // email mapper - SAML reads an assertion attribute, so the key is attribute.name and never claim
        server.expect(requestTo(samlMappersUrl)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.config['attribute.name']").value("email"))
                .andExpect(jsonPath("$.config.claim").doesNotExist()).andRespond(withStatus(HttpStatus.CREATED));

        // name mapper - the asserted full name lands in displayName
        server.expect(requestTo(samlMappersUrl)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.name").value("display-name-importer"))
                .andExpect(jsonPath("$.config['attribute.name']").value("name"))
                .andExpect(jsonPath("$.config['user.attribute']").value("displayName"))
                .andExpect(jsonPath("$.config.claim").doesNotExist()).andRespond(withStatus(HttpStatus.CREATED));

        // groups mapper
        server.expect(requestTo(samlMappersUrl)).andRespond(withStatus(HttpStatus.CREATED));

        expectProviderLinked(server, ORG_LINK_URL, samlAlias);
        expectOrganizationAlreadyRouted(server, "org-1", samlAlias);
        expectHealthySamlVerification(server, samlIdpUrl);
        expectProviderEnabled(server, samlIdpUrl);

        // then
        assertDoesNotThrow(() -> adapter.upsertConnection(specFor(samlAlias, SsoProtocol.SAML, "Acme SAML",
                Map.of("singleSignOnServiceUrl", "https://idp/saml"))));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - OIDC name mapper imports the full name into displayName
    // -------------------------------------------------------------------------

    @Test
    void oidcNameMapperImportsFullNameIntoDisplayName() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // email mapper - OIDC reads a token claim
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.name").value("email-importer"))
                .andExpect(jsonPath("$.config.claim").value("email"))
                .andExpect(jsonPath("$.config['user.attribute']").value("email"))
                .andExpect(jsonPath("$.config.syncMode").value("IMPORT")).andRespond(withStatus(HttpStatus.CREATED));

        // name mapper - the full name claim is `name`, and it lands in displayName
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.name").value("display-name-importer"))
                .andExpect(jsonPath("$.config.claim").value("name"))
                .andExpect(jsonPath("$.config['user.attribute']").value("displayName"))
                .andExpect(jsonPath("$.config.syncMode").value("FORCE")).andRespond(withStatus(HttpStatus.CREATED));

        // groups + picture mappers
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));

        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
        expectHealthyVerification(server);
        expectProviderEnabled(server, IDP_ALIAS_URL);

        // then
        assertDoesNotThrow(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // ensureOrganization - fuzzy search returns wrong-alias org → create new one
    // -------------------------------------------------------------------------

    @Test
    void upsertCreatesOrganisationWhenSearchReturnsOnlyMismatchedAlias() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        // 1. token
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // 2. idp get - not found
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // 3. org search returns alias "default-test" (fuzzy match) - NOT an exact match for "default".
        // Its NAME is exactly "default": only a filter that matches on alias rejects this org and creates a new
        // one, so widening the filter to also accept a name match makes this test fail.
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[{\"id\":\"org-other\",\"name\":\"default\",\"alias\":\"default-test\"}]",
                        MediaType.APPLICATION_JSON));

        // 4. org create - must be called because no exact match was found
        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED).header("Location",
                        BASE_URL + "/admin/realms/" + REALM + "/organizations/org-1"));

        // 5. idp create
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 6. mapper reconciliation reads current mappers first - none exist yet
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // 7-10. mappers
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));

        // 11. org link
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // 12-14. post-provisioning verification
        expectHealthyVerification(server);
        expectProviderEnabled(server, IDP_ALIAS_URL);

        // when
        adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme")));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // reconcileMappers - a mapper whose type drifted from what provisioning intends is replaced
    // -------------------------------------------------------------------------

    @Test
    void reUpsertReplacesAMapperWhoseTypeChanged() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, "acme-okta");
        server.expect(requestTo(ORG_SEARCH_URL)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT)).andRespond(withSuccess());

        // existing mappers: email/name/picture correct, groups-importer still the dead type
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(EXISTING_MAPPERS_WITH_DEAD_GROUPS_JSON, MediaType.APPLICATION_JSON));
        // only the groups mapper is replaced: DELETE old, POST new
        server.expect(requestTo(MAPPERS_URL + "/m3")).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.name").value("groups-importer"))
                .andExpect(jsonPath("$.identityProviderMapper").value("oidc-user-attribute-idp-mapper"))
                .andRespond(withStatus(HttpStatus.CREATED));

        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
        expectHealthyVerification(server);

        // when
        adapter.upsertConnection(
                ownedSpecFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme")));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // postMapper - 409 Conflict is idempotent (duplicate mapper names tolerated)
    // -------------------------------------------------------------------------

    @Test
    void upsertToleratesConflictOnMapperPost() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        // 1. token
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // 2. idp get - not found
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // 3. org search - existing org
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));

        // 4. idp create
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 5. mapper reconciliation reads current mappers first - none exist yet
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // 6-9. mappers - all return 409 Conflict (a concurrent upsert raced this one)
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CONFLICT));

        // 8. org link
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // 9-11. post-provisioning verification
        expectHealthyVerification(server);
        expectProviderEnabled(server, IDP_ALIAS_URL);

        // then
        assertDoesNotThrow(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        server.verify();
    }

    // -------------------------------------------------------------------------
    // linkToOrganization - 409 Conflict is idempotent (a concurrent upsert won the link race)
    // -------------------------------------------------------------------------

    @Test
    void upsertToleratesConflictOnOrgIdpLink() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        // 1. token
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // 2. idp get - not found
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // 3. org search - existing org
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));

        // 4. idp create
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 5. mapper reconciliation reads current mappers first - none exist yet
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // 6-9. mappers - succeed normally
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));

        // 10. org link - 409 because a concurrent upsert linked the IdP between the read and this write. The link
        // that race left behind may well be UNMANAGED, so the settings are written regardless.
        expectNoExistingOrganizationLink(server, ORG_LINK_URL);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CONFLICT));
        expectLinkMadeManaged(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // 11-15. post-provisioning verification
        expectHealthyVerification(server);
        expectProviderEnabled(server, IDP_ALIAS_URL);

        // then
        assertDoesNotThrow(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        server.verify();
    }

    // -------------------------------------------------------------------------
    // linkIdentityProvider - what the Organization's identity-provider list says decides what is written
    // -------------------------------------------------------------------------

    /**
     * A link that predates provisioning's settings, or one an administrator created by hand, is UNMANAGED: its members
     * would join as unmanaged and never be sent back to their provider. It is already a link, so it is not created
     * again; only its settings are written.
     */
    @Test
    void upsertMakesAnUnmanagedLinkManagedWithoutLinkingTheProviderAgain() {

        // given - no link POST is registered, so attempting one fails the mock
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectOwnedOktaRewritten(server);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess("""
                [{"alias":"acme-okta","organizationLinks":[
                  {"organizationId":"org-1","autoMembership":false,"membershipType":"UNMANAGED"}]}]""",
                MediaType.APPLICATION_JSON));
        expectLinkMadeManaged(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
        expectHealthyVerification(server);

        // when
        adapter.upsertConnection(ownedOktaSpec().organizationDomains(List.of("acme.example")).build());

        // then
        server.verify();
    }

    /**
     * The Organization lists the provider, but the provider's own links name only some other Organization. That is a
     * link to this one with no settings at all, so its settings are written - and the provider is not linked a second
     * time, which Keycloak would refuse with 409.
     */
    @Test
    void upsertWritesTheSettingsOfAListedProviderWhoseLinksNameAnotherOrganization() {

        // given - no link POST is registered, so attempting one fails the mock
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectOwnedOktaRewritten(server);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess("""
                [{"alias":"acme-okta","organizationLinks":[
                  {"organizationId":"org-2","autoMembership":true,"membershipType":"MANAGED"}]}]""",
                MediaType.APPLICATION_JSON));
        expectLinkMadeManaged(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
        expectHealthyVerification(server);

        // when
        adapter.upsertConnection(ownedOktaSpec().organizationDomains(List.of("acme.example")).build());

        // then
        server.verify();
    }

    /** An Organization's identity-provider list read back with no body lists nothing, so the provider is linked. */
    @Test
    void upsertLinksTheProviderWhenTheOrganizationsProviderListComesBackEmpty() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectOwnedOktaRewritten(server);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().string("\"acme-okta\"")).andRespond(withStatus(HttpStatus.CREATED));
        expectLinkMadeManaged(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
        expectHealthyVerification(server);

        // when
        adapter.upsertConnection(ownedOktaSpec().organizationDomains(List.of("acme.example")).build());

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // route - one connection's write decides only its own part of the Organization's shared domain list
    // -------------------------------------------------------------------------

    /**
     * Another connection of the same Organization routes its own domain to its own provider. This write must carry that
     * binding across exactly as Keycloak holds it, because Keycloak overwrites a held domain's binding with whatever
     * the body says: a domain written back without it is the sibling's members unrouted. The domain this write does
     * route keeps its verified flag.
     */
    @Test
    void upsertCarriesASiblingConnectionsDomainBindingAcrossUntouched() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectOwnedOktaRewritten(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationRerouted(server, ORG_1_URL,
                defaultOrganization("{\"name\":\"acme.example\",\"verified\":true}",
                        "{\"name\":\"sibling.example\",\"verified\":true,\"identityProviderAlias\":\"default-entra\","
                                + "\"autoRedirect\":true}"));
        expectHealthyVerification(server);

        // when
        adapter.upsertConnection(ownedOktaSpec().organizationDomains(List.of("acme.example", "sibling.example"))
                .provedByRecord(Set.of("sibling.example")).build());

        // then
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain("acme.example", false, "acme-okta", true),
                new OrganizationDomain("sibling.example", true, "default-entra", true));
        server.verify();
    }

    /**
     * A domain still bound to one of this connection's own providers, which this write no longer routes, is unbound
     * rather than left selecting a provider the connection has stopped serving it through. It stays in the
     * Organization, verified as it was, because the domain list says it should.
     */
    @Test
    void upsertUnbindsADomainThisConnectionNoLongerRoutes() {

        // given
        var legacyAlias = "acme-okta--legacy-example";
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectOwnedOktaRewritten(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationRerouted(server, ORG_1_URL,
                defaultOrganization(routedDomain("acme.example", "acme-okta"),
                        "{\"name\":\"legacy.example\",\"verified\":true,\"identityProviderAlias\":\"" + legacyAlias
                                + "\",\"autoRedirect\":true}"));
        expectHealthyVerification(server);

        // when
        adapter.upsertConnection(ownedOktaSpec().organizationDomains(List.of("acme.example", "legacy.example"))
                .ownedAliases(List.of("acme-okta", legacyAlias)).build());

        // then
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain("acme.example", false, "acme-okta", true),
                new OrganizationDomain("legacy.example", false, null, false));
        server.verify();
    }

    /**
     * An empty domain list is no instruction to blank the Organization: other connections may be routing by the domains
     * it holds. Every held domain is kept, and this connection's own route is still written.
     */
    @Test
    void upsertNeverBlanksTheOrganizationsDomainsWhenTheConnectionDeclaresNone() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectOwnedOktaRewritten(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationRerouted(server, ORG_1_URL,
                defaultOrganization(unroutedDomain("partner.example"), unroutedDomain("acme.example")));
        expectHealthyVerification(server);

        // when
        adapter.upsertConnection(ownedOktaSpec().organizationDomains(List.of()).build());

        // then
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain("partner.example", false, null, false),
                new OrganizationDomain("acme.example", false, "acme-okta", true));
        server.verify();
    }

    @Test
    void upsertWritesOverAProviderThatCarriesTheConnectionsMarkerWithoutARowNamingIt() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(STORED_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectCurrentMappers(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
        expectHealthyVerification(server);

        // when
        adapter.upsertConnection(ownedOktaSpec().ownedAliases(List.of()).build());

        // then
        server.verify();
    }

    @Test
    void settlingBringsTheDomainsThatAreDueInLineAndLeavesTheOthers() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectOrganizationFound(server);
        expectProvidersOfTheOrganization(server, "[{\"alias\":\"acme-entra\"}]");
        expectOrganizationRerouted(server, ORG_1_URL, defaultOrganization(routedDomain("acme.example", "acme-okta"),
                routedDomain("by-hand.example", "acme-okta"), routedDomain("withdrawn.example", "acme-okta")));

        // when
        adapter.settle("default",
                DomainSettlement.builder().due(Set.of("acme.example", "withdrawn.example"))
                        .claimed(Set.of("acme.example")).proved(List.of(new ProvedDomain("acme.example", 7L)))
                        .aliasByDomain(Map.of("acme.example", "acme-entra")).leftovers(Set.of()).build());

        // then
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain("acme.example", false, "acme-entra", true),
                new OrganizationDomain("by-hand.example", false, "acme-okta", true));
        server.verify();
    }

    @Test
    void settlingRemovesOnlyWhatAnIncompleteWriteLeftBehind() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectOrganizationFound(server);
        expectProvidersOfTheOrganization(server, """
                [{"alias":"acme-okta","config":{"axonia.connection":"acme-okta"}},
                 {"alias":"acme-left","config":{"axonia.connection":"acme-left"}},
                 {"alias":"unknown","config":{"axonia.connection":"unknown"}},
                 {"alias":"by-hand","config":{}}, {"alias":"bare"}]""");
        server.expect(requestTo(ORG_1_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(defaultOrganization("{\"name\":\"default.hub.invalid\",\"verified\":false}"),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE_URL + "/admin/realms/axonia/identity-provider/instances/acme-left"))
                .andExpect(method(HttpMethod.DELETE)).andRespond(withStatus(HttpStatus.NO_CONTENT));

        // when
        adapter.settle("default", settlementOfNothing().leftovers(Set.of("acme-left", "bare", "gone")).build());

        // then
        assertThat(writtenOrganizations).isEmpty();
        server.verify();
    }

    @Test
    void settlingAnOrganizationKeycloakDoesNotHoldWritesNothing() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // when
        adapter.settle("default", settlementOfNothing().build());

        // then
        server.verify();
    }

    private static DomainSettlement.DomainSettlementBuilder settlementOfNothing() {

        return DomainSettlement.builder().due(Set.of()).claimed(Set.of()).proved(List.of()).aliasByDomain(Map.of())
                .leftovers(Set.of());
    }

    private static void expectProvidersOfTheOrganization(MockRestServiceServer server, String providers) {

        server.expect(requestTo(ORG_1_URL + "/identity-providers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(providers, MediaType.APPLICATION_JSON));
    }

    private static void expectOrganizationFound(MockRestServiceServer server) {
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
    }

    /** A re-upsert of the owned acme-okta provider on org-1, up to and including its mapper reconcile. */
    private static void expectOwnedOktaRewritten(MockRestServiceServer server) {
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, "acme-okta");
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
    }

    private static BrokerConnectionSpec.BrokerConnectionSpecBuilder ownedOktaSpec() {
        return BrokerConnectionSpec.builder().organizationId("default").baseAlias("acme-okta")
                .routes(List.of(new BrokerRoute("acme.example", "acme-okta"))).protocol(SsoProtocol.OIDC)
                .displayName("Acme Okta").provider(IdpProvider.GENERIC_OIDC)
                .providerConfig(Map.of("issuer", "https://okta/acme")).ownedAliases(List.of("acme-okta"));
    }

    // -------------------------------------------------------------------------
    // First-time create + 400 from mapper/org-link → must propagate (Fix 2)
    // -------------------------------------------------------------------------

    @Test
    void firstTimeCreate_mapperBadRequest_propagates() {

        // given
        // First-time create: IdP absent → POST. A 400 from the mapper is a genuine broker rejection
        // (e.g. invalid SAML mapper type) and must NOT be swallowed - the row must stay DRAFT.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        // IdP does NOT exist → exists=false → POST
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        // Mapper returns 400 on first-time create - must throw, not be silently ignored, after deleting the provider
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // then
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.client.RestClientException.class,
                () -> adapter.upsertConnection(specFor("acme-okta", SsoProtocol.OIDC, "Acme", Map.of())));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // ensureOrganization - an org whose display name differs from its alias is still reused.
    // Keycloak enforces uniqueness on alias, so matching on name would attempt a create that
    // Keycloak rejects with 409 "A organization with the same alias already exists".
    // -------------------------------------------------------------------------

    @Test
    void upsertConnection_organizationNameDiffersFromAlias_reusesItInsteadOfCreating() {

        // given
        // ignoreExpectOrder: a zero-count expectation cannot sit in the ordered queue - the ordered manager would
        // demand it match the next request. Unordered matching is what lets it act as a genuine prohibition.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        var adapter = adapterOn(builder);
        var orgLinkUrl = BASE_URL + "/admin/realms/" + REALM + "/organizations/kc-org-1/identity-providers";

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // the enterprise provisioner creates name "Default" with alias "default" when --name is capitalised
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess("""
                [{"id":"kc-org-1","name":"Default","alias":"default"}]
                """, MediaType.APPLICATION_JSON));
        expectNoOrganizationCreation(server);

        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));

        // the id the link and the route use is the one the search returned, proving the existing org was reused
        expectProviderLinked(server, orgLinkUrl, "acme-okta");
        expectOrganizationAlreadyRouted(server, "kc-org-1", "acme-okta");
        expectHealthyVerification(server);
        expectProviderEnabled(server, IDP_ALIAS_URL);

        // when
        adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme")));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // ensureOrganization - the created org carries alias = axonia organization id
    // -------------------------------------------------------------------------

    @Test
    void upsertConnection_organizationAbsent_createsItWithAnExplicitAlias() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.alias").value("default"))
                .andExpect(jsonPath("$.name").value("organization:default")).andRespond(withStatus(HttpStatus.CREATED)
                        .header("Location", BASE_URL + "/admin/realms/" + REALM + "/organizations/org-1"));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
        expectHealthyVerification(server);
        expectProviderEnabled(server, IDP_ALIAS_URL);

        // when
        adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme")));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // verifyConnection - post-provisioning checks
    // -------------------------------------------------------------------------

    @Test
    void verifyConnection_healthyWhenTypesSupportedAndAttributesDeclared() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        expectHealthyVerification(server);

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isTrue();
        assertThat(check.detail()).isNull();
        server.verify();
    }

    @Test
    void verifyConnection_unhealthyWhenAMapperTypeIsUnsupported() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL))
                .andRespond(withSuccess(EXISTING_MAPPERS_WITH_DEAD_GROUPS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("oidc-group-idp-mapper");
        server.verify();
    }

    @Test
    void verifyConnection_unhealthyWhenAnImportedAttributeIsNotDeclared() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        // groups is declared (multivalued) so the groups check passes and the violation isolates to picture,
        // which this profile omits - matching the assertion below.
        server.expect(requestTo(PROFILE_URL)).andRespond(
                withSuccess("{\"attributes\":[{\"name\":\"username\"},{\"name\":\"email\"},{\"name\":\"displayName\"},"
                        + "{\"name\":\"groups\",\"multivalued\":true}]}", MediaType.APPLICATION_JSON));

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("does not declare").contains("picture");
        server.verify();
    }

    @Test
    void verifyConnection_unhealthyWhenGroupsIsNotMultivalued() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(
                withSuccess("{\"attributes\":[{\"name\":\"username\"},{\"name\":\"email\"},{\"name\":\"displayName\"},"
                        + "{\"name\":\"picture\"},{\"name\":\"groups\"}]}", MediaType.APPLICATION_JSON));

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("multivalued");
        server.verify();
    }

    @Test
    void verifyConnection_unhealthyWhenAnIntendedMapperIsMissing() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("email-importer").contains("not provisioned");
        server.verify();
    }

    @Test
    void verifyConnection_healthyWhenAMapperImportsNoAttribute() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL))
                .andRespond(withSuccess(MAPPERS_WITH_ONE_IMPORTING_NOTHING_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        expectIdpAndOrganizationReads(server, IDP_ALIAS_URL, HEALTHY_OIDC_IDP_JSON);

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isTrue();
        assertThat(check.detail()).isNull();
        server.verify();
    }

    @Test
    void verifyConnection_unhealthyWhenTheProviderIsDisabled() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        expectHealthyMapperReads(server);
        expectIdpAndOrganizationReads(server, IDP_ALIAS_URL,
                HEALTHY_OIDC_IDP_JSON.replaceFirst("\\{", "{\"enabled\":false,"));

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("identity provider acme-okta is disabled");
        server.verify();
    }

    @Test
    void verifyConnection_unhealthyWhenProfileDeclaresNoAttributesAtAll() {

        // given
        // Realm re-import wiped the declarative user profile: Keycloak returns a profile body with no
        // attributes field at all, not an error. The first imported attribute must be reported missing,
        // not crash the check.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("does not declare").contains("email");
        server.verify();
    }

    /** The mapper and profile reads every verification below passes, so each fails only where it means to. */
    private static void expectHealthyMapperReads(MockRestServiceServer server) {
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
    }

    /**
     * Since Keycloak 26.8 it is the Organization's domain that selects a provider, so a domain held but bound to some
     * other provider routes this connection's members away from it. The detail leads with the domain, as every routed
     * verdict does, and names where the domain goes instead.
     */
    @Test
    void verifyConnection_unhealthyWhenTheOrganizationRoutesTheDomainToAnotherProvider() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        expectHealthyMapperReads(server);
        expectIdpAndOrganizationReads(server, IDP_ALIAS_URL, HEALTHY_OIDC_IDP_JSON,
                "[" + defaultOrganization(routedDomain("acme.example", "acme-other")) + "]");

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).isEqualTo("acme.example: organization default does not route acme.example to "
                + "identity provider acme-okta (routes it to acme-other)");
        server.verify();
    }

    /**
     * A link left UNMANAGED is one whose members join as unmanaged and are never sent back to their provider, so it is
     * reported rather than passed as a link like any other. The Organization is read with the provider, because the
     * link is judged against it.
     */
    @Test
    void verifyConnection_unhealthyWhenTheProviderIsLinkedUnmanaged() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        expectHealthyMapperReads(server);
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        HEALTHY_OIDC_IDP_JSON.replace("\"autoMembership\":true,\"membershipType\":\"MANAGED\"",
                                "\"autoMembership\":false,\"membershipType\":\"UNMANAGED\""),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL))
                .andRespond(withSuccess(ORG_WITH_DOMAIN_JSON, MediaType.APPLICATION_JSON));

        // when
        var check = adapter.verifyConnection(oktaCheckSpec());

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("acme-okta is linked to its organization as UNMANAGED");
        server.verify();
    }

    /**
     * A provider serving no domain is checked against the Organization too: a domain still bound to it signs people in
     * through a provider nobody routed them to. Its detail names no domain of its own, because it has none.
     */
    @Test
    void verifyConnection_unhealthyWhenAProviderServingNoDomainIsStillRoutedTo() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        expectHealthyMapperReads(server);
        expectIdpAndOrganizationReads(server, IDP_ALIAS_URL, HEALTHY_OIDC_IDP_JSON);

        // when
        var check = adapter.verifyConnection(unroutedOktaCheckSpec());

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).isEqualTo("organization default still routes acme.example to identity provider "
                + "acme-okta, which does not serve it");
        server.verify();
    }

    /** The same provider is healthy once the Organization routes nothing to it - which only reading it can tell. */
    @Test
    void verifyConnection_healthyWhenAProviderServingNoDomainIsRoutedToByNothing() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        expectHealthyMapperReads(server);
        expectIdpAndOrganizationReads(server, IDP_ALIAS_URL, HEALTHY_OIDC_IDP_JSON,
                "[" + defaultOrganization(unroutedDomain("acme.example")) + "]");

        // when
        var check = adapter.verifyConnection(unroutedOktaCheckSpec());

        // then
        assertThat(check.healthy()).isTrue();
        server.verify();
    }

    private static ConnectionCheckSpec unroutedOktaCheckSpec() {
        return ConnectionCheckSpec.builder().organizationId("default").baseAlias("acme-okta").routes(List.of())
                .protocol(SsoProtocol.OIDC).provider(IdpProvider.GENERIC_OIDC).build();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - update path: verification failure must NOT delete the pre-existing connection.
    // This is the more important of the two compensation tests - deleting here would destroy a working
    // customer connection, which is worse than the orphan the create-path compensation guards against.
    // -------------------------------------------------------------------------

    @Test
    void upsertConnection_updatePath_doesNotDeleteExistingIdpWhenVerificationFails() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        // idp already exists -> exists=true (update path), checked before the organization lookup
        givenIdpExists(server, "acme-okta");
        server.expect(requestTo(ORG_SEARCH_URL)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT)).andRespond(withSuccess());
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
        // verification: profile lost the groups declaration (realm drift)
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(
                withSuccess("{\"attributes\":[{\"name\":\"username\"},{\"name\":\"email\"},{\"name\":\"displayName\"},"
                        + "{\"name\":\"picture\"}]}", MediaType.APPLICATION_JSON));

        // when / then - no further requests are registered: no extra token fetch, no DELETE of the
        // existing identity provider. MockRestServiceServer fails immediately on any unexpected call.
        assertThatThrownBy(() -> adapter.upsertConnection(
                ownedSpecFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))))
                .isInstanceOf(BrokerVerificationException.class).hasMessageContaining("groups");
        server.verify();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - create path: verification failure deletes the identity provider this call created,
    // so a failed create leaves no orphan carrying the customer's email domains.
    // -------------------------------------------------------------------------

    @Test
    void upsertConnection_createPath_deletesIdpWhenVerificationFails() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        // 1. token
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // 2. idp get - not found -> exists=false (create path), checked before the organization lookup
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // 3. org search - existing org
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));

        // 4. idp create
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 5. mapper reconciliation reads current mappers first - none exist yet
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // 6-9. attribute mappers
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));

        // 10. link idp to organisation
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // 11-13. post-provisioning verification: profile lost the groups declaration (realm drift)
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(
                withSuccess("{\"attributes\":[{\"name\":\"username\"},{\"name\":\"email\"},{\"name\":\"displayName\"},"
                        + "{\"name\":\"picture\"}]}", MediaType.APPLICATION_JSON));

        // 14. compensating cleanup: the DELETE of each alias this call created, on the token already held
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when / then
        assertThatThrownBy(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))))
                .isInstanceOf(BrokerVerificationException.class).hasMessageContaining("groups");
        server.verify();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - create path: the compensating cleanup DELETE itself fails. The failure is logged and
    // attached as suppressed so the original BrokerVerificationException - the diagnostic an administrator
    // actually needs - still propagates instead of being masked by the cleanup error.
    // -------------------------------------------------------------------------

    @Test
    void upsertConnection_createPath_cleanupFailureDoesNotMaskTheVerificationError() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        // 1. token
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));

        // 2. idp get - not found -> exists=false (create path), checked before the organization lookup
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        // 3. org search - existing org
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));

        // 4. idp create
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));

        // 5. mapper reconciliation reads current mappers first - none exist yet
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // 6-9. attribute mappers
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));

        // 10. link idp to organisation
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        // 11-13. post-provisioning verification: profile lost the groups declaration (realm drift)
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(
                withSuccess("{\"attributes\":[{\"name\":\"username\"},{\"name\":\"email\"},{\"name\":\"displayName\"},"
                        + "{\"name\":\"picture\"}]}", MediaType.APPLICATION_JSON));

        // 14. compensating cleanup: the DELETE of each alias this call created, on the token already held, fails
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        // when / then - the original verification detail still propagates, carrying the cleanup failure as suppressed
        assertThatThrownBy(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))))
                .isInstanceOf(BrokerVerificationException.class).hasMessageContaining("groups")
                .satisfies(thrown -> assertThat(thrown.getSuppressed()).singleElement()
                        .isInstanceOf(RestClientException.class));
        server.verify();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - a verification read that throws is compensated exactly like an unhealthy verdict on a
    // create, and never on an update.
    // -------------------------------------------------------------------------

    /**
     * Keycloak refusing the token on the provider read throws rather than reporting the provider absent, and a throw
     * must not skip the cleanup an unhealthy verdict runs: the caller's transaction rolls the row back, so a provider
     * left behind would carry the customer's domains with nothing in the database to find it by. The refused token is
     * dropped, so the DELETE carries a fresh one.
     */
    @Test
    void upsertConnection_createPath_deletesTheProviderItCreatedWhenTheProviderReadIsRefused() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectFreshOidcCreateWrites(server);
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        var thrown = catchThrowable(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    /**
     * The same rule for every other verification read, here the first one, with the cleanup itself failing: the read's
     * failure is what the administrator must see, so it propagates and carries the cleanup failure as suppressed.
     */
    @Test
    void upsertConnection_createPath_aFailedVerificationReadKeepsItsOwnErrorWhenTheCleanupFailsToo() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectFreshOidcCreateWrites(server);
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        // when
        var thrown = catchThrowable(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(HttpServerErrorException.ServiceUnavailable.class);
        assertThat(thrown.getSuppressed()).singleElement().isInstanceOf(RestClientException.class)
                .extracting(Throwable::getMessage).asString().contains("DELETE identity-provider/acme-okta");
    }

    /** An update is never rolled back, whichever way its verification fails: nothing it did not create is deleted. */
    @Test
    void upsertConnection_updatePath_deletesNothingWhenAVerificationReadFails() {

        // given - no DELETE is registered, so attempting one fails the mock
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, "acme-okta");
        server.expect(requestTo(ORG_SEARCH_URL)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.PUT)).andRespond(withSuccess());
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        // when
        var thrown = catchThrowable(() -> adapter.upsertConnection(
                ownedSpecFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(HttpServerErrorException.ServiceUnavailable.class);
        assertThat(thrown.getSuppressed()).isEmpty();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - a create that fails before verification is compensated exactly as one that fails in it.
    // -------------------------------------------------------------------------

    /**
     * The provider is already created when its mappers are reconciled, and the caller's transaction rolls the row back
     * on any failure, so a reconcile that throws would otherwise leave an enabled provider carrying the customer's
     * domain with nothing in the database to find it by.
     */
    @Test
    void upsertConnection_createPath_deletesTheProviderItCreatedWhenTheMapperReconcileFails() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectFreshOidcProviderCreated(server);
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        var thrown = catchThrowable(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(HttpServerErrorException.ServiceUnavailable.class);
        assertThat(thrown.getSuppressed()).isEmpty();
    }

    /** The same for the link to the Organization. */
    @Test
    void upsertConnection_createPath_deletesTheProviderItCreatedWhenTheOrganizationLinkFails() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectFreshOidcProviderCreated(server);
        expectFreshMappersCreated(server);
        expectNoExistingOrganizationLink(server, ORG_LINK_URL);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        var thrown = catchThrowable(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(RestClientException.class).hasMessageContaining("identity-providers");
    }

    /**
     * The same for routing the Organization's domain, the last write before verification. Keycloak refusing the binding
     * - {@code 400 Identity provider is not associated with organization}, for one - leaves a provider no domain
     * selects, but an enabled one nobody's row records.
     */
    @Test
    void upsertConnection_createPath_deletesTheProviderItCreatedWhenRoutingTheOrganizationFails() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectFreshOidcProviderCreated(server);
        expectFreshMappersCreated(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        server.expect(requestTo(ORG_1_URL)).andExpect(method(HttpMethod.GET)).andRespond(
                withSuccess(defaultOrganization(unroutedDomain("acme.example")), MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_1_URL)).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        var thrown = catchThrowable(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(HttpClientErrorException.BadRequest.class);
        assertThat(thrown.getSuppressed()).isEmpty();
    }

    /**
     * An Organization read that answers no body is a failed route, never one with nothing to change: read as an empty
     * Organization, the write that follows would replace every domain it holds - a sibling connection's included - with
     * only this connection's.
     */
    @Test
    void upsertConnection_aBodilessOrganizationReadFailsTheRouteAndDeletesTheProviderItCreated() {

        // given - no Organization PUT is registered, so attempting one fails the mock
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        expectFreshOidcProviderCreated(server);
        expectFreshMappersCreated(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        server.expect(requestTo(ORG_1_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess());
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        var thrown = catchThrowable(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(RestClientException.class).hasMessageContaining("org-1")
                .hasMessageContaining("returned no body");
    }

    /**
     * A create whose answer never arrived may still have been committed by a slow Keycloak, and the caller's retry
     * would then be refused as an alias in use. Only a 409 proves the provider is someone else's, and a 404 on the
     * cleanup is success, so any other failure of the create is cleaned up.
     */
    @Test
    void upsertConnection_createPath_deletesTheProviderWhoseCreateTimedOut() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        var thrown = catchThrowable(() -> adapter.upsertConnection(
                specFor("acme-okta", SsoProtocol.OIDC, "Acme Okta", Map.of("issuer", "https://okta/acme"))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(ResourceAccessException.class);
    }

    /**
     * Only a provider this call did create is deleted. A create refused with 409 means another caller took the alias
     * between this call's existence check and its write, so that provider is theirs, and deleting it would cut their
     * sign-in.
     */
    @Test
    void upsertConnection_aRefusedCreateDeletesOnlyTheProvidersThisCallCreated() {

        // given - no DELETE of the second alias is registered, so attempting one fails the mock
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpAbsent(server, BASE_ALIAS);
        givenIdpAbsent(server, SECOND_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_WITH_BOTH_DOMAINS + "]", MediaType.APPLICATION_JSON));
        expectRouteProvisioned(server, BASE_ALIAS);
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS))).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        var thrown = catchThrowable(() -> adapter.upsertConnection(org1Spec(
                List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS), new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS)),
                List.of(), List.of(FIRST_DOMAIN, SECOND_DOMAIN))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(HttpClientErrorException.Conflict.class);
    }

    /** Every write of a first-time OIDC create, up to the verification that follows it. */
    private static void expectFreshOidcCreateWrites(MockRestServiceServer server) {
        expectFreshOidcProviderCreated(server);
        expectFreshMappersCreated(server);
        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");
    }

    /** A first-time OIDC create up to and including the provider's creation. */
    private static void expectFreshOidcProviderCreated(MockRestServiceServer server) {
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(
                "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
    }

    /** The mapper reconcile of a provider that has none yet: one read, four creates. */
    private static void expectFreshMappersCreated(MockRestServiceServer server) {
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        for (var mapper = 0; mapper < 4; mapper++) {
            server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        }
    }

    // -------------------------------------------------------------------------
    // upsertConnection - the Entra OIDC directory-id importer
    // -------------------------------------------------------------------------

    /** The verification reads for an Entra OIDC connection: the same five mappers provisioning just posted. */
    private static final String ENTRA_OIDC_HEALTHY_MAPPERS_JSON = """
            [
             {"id":"m1","name":"email-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"email","claim":"email"}},
             {"id":"m2","name":"display-name-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"displayName","claim":"name"}},
             {"id":"m3","name":"groups-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"groups","claim":"groups"}},
             {"id":"m4","name":"picture-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"INHERIT","user.attribute":"picture","claim":"picture"}},
             {"id":"m5","name":"entra-tid-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"entra_tid","claim":"tid"}}
            ]""";

    private static final String ENTRA_OIDC_PROFILE_JSON = """
            {"attributes":[{"name":"username"},{"name":"email"},{"name":"displayName"},{"name":"picture"},
                           {"name":"entra_tid"},{"name":"groups","multivalued":true}]}""";

    /**
     * OIDC is the only arm whose {@code tid} comes from Microsoft, so it is the arm the whole proof rests on, and the
     * claim name is the one thing in it that could not be verified against a live Entra sign-in from this checkout.
     * Getting it wrong costs every Entra customer their Microsoft Graph access silently, so the posted body is asserted
     * key by key rather than merely counted.
     */
    @Test
    void anEntraOidcConnectionImportsTheDirectoryIdFromTheTidClaim() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_ALIAS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_CREATE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED).header("Location",
                        BASE_URL + "/admin/realms/" + REALM + "/organizations/org-1"));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // email, display name, groups, picture - then the one this test is about, last in intendedMappers order
        for (var i = 0; i < 4; i++) {
            server.expect(requestTo(MAPPERS_URL)).andRespond(withStatus(HttpStatus.CREATED));
        }
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("entra-tid-importer"))
                .andExpect(jsonPath("$.identityProviderMapper").value("oidc-user-attribute-idp-mapper"))
                .andExpect(jsonPath("$.config.claim").value("tid"))
                .andExpect(jsonPath("$.config['user.attribute']").value("entra_tid"))
                .andExpect(jsonPath("$.config.syncMode").value("FORCE")).andRespond(withStatus(HttpStatus.CREATED));

        expectProviderLinked(server, ORG_LINK_URL, "acme-okta");
        expectOrganizationAlreadyRouted(server, "org-1", "acme-okta");

        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ENTRA_OIDC_HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ENTRA_OIDC_PROFILE_JSON, MediaType.APPLICATION_JSON));
        expectIdpAndOrganizationReads(server, IDP_ALIAS_URL, HEALTHY_OIDC_IDP_JSON);
        expectProviderEnabled(server, IDP_ALIAS_URL);

        // when
        adapter.upsertConnection(BrokerConnectionSpec.builder().organizationId("default").baseAlias("acme-okta")
                .routes(List.of(new BrokerRoute("acme.example", "acme-okta"))).protocol(SsoProtocol.OIDC)
                .displayName("Acme Entra").organizationDomains(List.of("acme.example")).provider(IdpProvider.ENTRA)
                .providerConfig(Map.of("issuer", "https://login.microsoftonline.com/tenant-1/v2.0")).build());

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // upsertConnection - fan-out across every route the connection declares
    // -------------------------------------------------------------------------

    private static final String ORG1_SEARCH_URL = BASE_URL + "/admin/realms/" + REALM + "/organizations?q=alias:org1";
    private static final String ORG1_URL = BASE_URL + "/admin/realms/" + REALM + "/organizations/org1-id";
    private static final String ORG1_LINK_URL = ORG1_URL + "/identity-providers";
    private static final String BASE_ALIAS = "org1-acme";
    private static final String SECOND_ALIAS = "org1-acme--acme-co-uk";
    private static final String FIRST_DOMAIN = "acme.example";
    private static final String SECOND_DOMAIN = "acme.co.uk";
    /** Both domains held, neither routed yet: the Organization a first two-route write starts from. */
    private static final String ORG1_WITH_BOTH_DOMAINS = organizationJson("org1-id", "org1",
            unroutedDomain(FIRST_DOMAIN), unroutedDomain(SECOND_DOMAIN));
    /** Each domain routed to its own route's provider: the Organization a healthy two-route write leaves behind. */
    private static final String ORG1_ROUTING_BOTH_DOMAINS = organizationJson("org1-id", "org1",
            routedDomain(FIRST_DOMAIN, BASE_ALIAS), routedDomain(SECOND_DOMAIN, SECOND_ALIAS));
    /** The first domain only, routed to the base alias: an existing single-route connection. */
    private static final String ORG1_ROUTING_FIRST_DOMAIN = organizationJson("org1-id", "org1",
            routedDomain(FIRST_DOMAIN, BASE_ALIAS));

    private static String idpUrlOf(String alias) {
        return BASE_URL + "/admin/realms/" + REALM + "/identity-provider/instances/" + alias;
    }

    private static final String MANAGED_LINK_TO_ORG1 = """
            "organizationLinks":[{"organizationId":"org1-id","autoMembership":true,"membershipType":"MANAGED"}],""";

    /** A provider of the org1 connection as verification reads it back: linked, marked, and carrying no routing. */
    private static String routedIdpJson(String alias) {
        return "{\"alias\":\"" + alias + "\"," + MANAGED_LINK_TO_ORG1 + "\"config\":{" + OIDC_ENDPOINT_KEYS
                + "\"axonia.connection\":\"" + BASE_ALIAS + "\"}}";
    }

    private static BrokerConnectionSpec org1Spec(List<BrokerRoute> routes, List<String> retiredAliases,
            List<String> organizationDomains) {
        return org1Spec(routes, retiredAliases, organizationDomains, routes.stream().map(BrokerRoute::alias).toList());
    }

    private static BrokerConnectionSpec org1Spec(List<BrokerRoute> routes, List<String> retiredAliases,
            List<String> organizationDomains, List<String> ownedAliases) {
        return BrokerConnectionSpec.builder().organizationId("org1").baseAlias(BASE_ALIAS).routes(routes)
                .retiredAliases(retiredAliases).protocol(SsoProtocol.OIDC).displayName("Acme")
                .organizationDomains(organizationDomains).provider(IdpProvider.GENERIC_OIDC)
                .providerConfig(Map.of("issuer", "https://idp.acme.example")).ownedAliases(ownedAliases).build();
    }

    private static void givenIdpAbsent(MockRestServiceServer server, String alias) {
        server.expect(requestTo(idpUrlOf(alias))).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
    }

    /**
     * The write half of one route: create the provider, reconcile its mappers, link it to the organization. Routing the
     * Organization's domains follows once every route's provider is linked.
     */
    private void expectRouteProvisioned(MockRestServiceServer server, String alias) {
        var mappersUrl = idpUrlOf(alias) + "/mappers";
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST)).andExpect(capturingPostedConfig())
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(mappersUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        for (var i = 0; i < 4; i++) {
            server.expect(requestTo(mappersUrl)).andRespond(withStatus(HttpStatus.CREATED));
        }
        expectProviderLinked(server, ORG1_LINK_URL, alias);
    }

    /** The five admin-API reads one healthy route's verification makes, in the order the verifier makes them. */
    private static void expectRouteVerifiedHealthy(MockRestServiceServer server, String alias) {
        expectRouteVerifiedWith(server, alias, routedIdpJson(alias));
    }

    private static void expectRouteVerifiedWith(MockRestServiceServer server, String alias, String storedIdpJson) {
        var idpUrl = idpUrlOf(alias);
        server.expect(requestTo(idpUrl + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrl + "/mapper-types")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrl)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(storedIdpJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_ROUTING_BOTH_DOMAINS + "]", MediaType.APPLICATION_JSON));
    }

    private final List<String> callOrder = new ArrayList<>();

    /**
     * Records the calls it is attached to, so an ordering requirement is asserted outright rather than left to the
     * mock's own in-order matching. Both are real guards here: an out-of-order call fails the mock as unexpected, and
     * the recorded sequence below says which order was required and why.
     */
    private RequestMatcher recordingCall() {
        return request -> callOrder.add(request.getMethod() + " " + request.getURI().getPath());
    }

    /**
     * One provider per route, each bound to its own domain. This is the defect the whole item is about: a connection
     * declaring two domains used to get one provider, so everybody on the second domain was told their address matched
     * an organization they had no account in.
     */
    @Test
    void upsertConnection_provisionsOneIdentityProviderPerRoute() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpAbsent(server, BASE_ALIAS);
        givenIdpAbsent(server, SECOND_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_WITH_BOTH_DOMAINS + "]", MediaType.APPLICATION_JSON));
        expectRouteProvisioned(server, BASE_ALIAS);
        expectRouteProvisioned(server, SECOND_ALIAS);
        expectOrganizationRerouted(server, ORG1_URL, ORG1_WITH_BOTH_DOMAINS);
        expectRouteVerifiedHealthy(server, BASE_ALIAS);
        expectRouteVerifiedHealthy(server, SECOND_ALIAS);
        expectProviderEnabled(server, idpUrlOf(BASE_ALIAS));
        expectProviderEnabled(server, idpUrlOf(SECOND_ALIAS));

        // when
        adapter.upsertConnection(org1Spec(
                List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS), new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS)),
                List.of(), List.of(FIRST_DOMAIN, SECOND_DOMAIN)));

        // then
        assertCarriesNoRoutingKeys(BASE_ALIAS);
        assertCarriesNoRoutingKeys(SECOND_ALIAS);
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain(FIRST_DOMAIN, false, BASE_ALIAS, true),
                new OrganizationDomain(SECOND_DOMAIN, false, SECOND_ALIAS, true));
        server.verify();
    }

    /** The same provider a succession-carrying upsert should have written, as verification reads it back. */
    private static String succeedingIdpJson(String alias) {
        return "{\"alias\":\"" + alias + "\"," + MANAGED_LINK_TO_ORG1 + "\"config\":{" + OIDC_ENDPOINT_KEYS
                + "\"axonia.connection\":\"" + BASE_ALIAS + "\",\"axonia.succeeds\":\"acme-legacy\","
                + "\"axonia.succeeds.until\":\"" + WINDOW_END + "\",\"axonia.succeeds.domain\":\"old.example\"}}";
    }

    /**
     * A full save composes the provider from the configuration its caller supplied, so a save carrying credentials
     * would drop a window the console had declared unless this path writes the keys back too. Verification then reads
     * them, which is what makes this test fail in both directions: the keys have to be written, and they have to say
     * what the spec declares.
     */
    @Test
    void upsertWritesTheSuccessionTheConnectionDeclares() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpAbsent(server, BASE_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_WITH_BOTH_DOMAINS + "]", MediaType.APPLICATION_JSON));
        expectRouteProvisioned(server, BASE_ALIAS);
        expectOrganizationRerouted(server, ORG1_URL, ORG1_WITH_BOTH_DOMAINS);
        expectRouteVerifiedWith(server, BASE_ALIAS, succeedingIdpJson(BASE_ALIAS));
        expectProviderEnabled(server, idpUrlOf(BASE_ALIAS));

        // when
        adapter.upsertConnection(BrokerConnectionSpec.builder().organizationId("org1").baseAlias(BASE_ALIAS)
                .routes(List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS, "old.example"))).protocol(SsoProtocol.OIDC)
                .displayName("Acme").organizationDomains(List.of(FIRST_DOMAIN, SECOND_DOMAIN))
                .provider(IdpProvider.GENERIC_OIDC).providerConfig(Map.of("issuer", "https://idp.acme.example"))
                .ownedAliases(List.of(BASE_ALIAS)).succeedsBaseAlias("acme-legacy").successionUntil(WINDOW_END)
                .build());

        // then
        assertThat(postedConfig(BASE_ALIAS)).containsEntry("axonia.succeeds", "acme-legacy")
                .containsEntry("axonia.succeeds.until", WINDOW_END.toString())
                .containsEntry("axonia.succeeds.domain", "old.example");
        server.verify();
    }

    /**
     * The Keycloak authenticator recognises a member arriving on a second alias of their own connection by this key
     * alone, so every provider a connection writes must carry it - the derived alias's provider as much as the base
     * one's, since the whole point is that a second alias can be recognised as the same connection.
     */
    @Test
    void everyProviderRecordsTheConnectionItBelongsTo() {

        // given - a connection with two routes
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpAbsent(server, BASE_ALIAS);
        givenIdpAbsent(server, SECOND_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_WITH_BOTH_DOMAINS + "]", MediaType.APPLICATION_JSON));
        expectRouteProvisioned(server, BASE_ALIAS);
        expectRouteProvisioned(server, SECOND_ALIAS);
        expectOrganizationRerouted(server, ORG1_URL, ORG1_WITH_BOTH_DOMAINS);
        expectRouteVerifiedHealthy(server, BASE_ALIAS);
        expectRouteVerifiedHealthy(server, SECOND_ALIAS);
        expectProviderEnabled(server, idpUrlOf(BASE_ALIAS));
        expectProviderEnabled(server, idpUrlOf(SECOND_ALIAS));

        // when
        adapter.upsertConnection(org1Spec(
                List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS), new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS)),
                List.of(), List.of(FIRST_DOMAIN, SECOND_DOMAIN)));

        // then - both posted bodies carry the connection's base alias, not their own alias
        assertThat(postedConfig(BASE_ALIAS)).containsEntry("axonia.connection", BASE_ALIAS);
        assertThat(postedConfig(SECOND_ALIAS)).containsEntry("axonia.connection", BASE_ALIAS);
        server.verify();
    }

    /**
     * Measured live against Keycloak 26.8: binding a domain to a provider not yet linked to the Organization is refused
     * with {@code 400 Identity provider '<alias>' is not associated with organization <name>}. So routing the
     * Organization after every provider is written and linked is a correctness requirement, not a matter of taste - an
     * edit adding a domain would fail outright on the server in any other order.
     */
    @Test
    void upsertConnection_routesANewDomainOnlyAfterLinkingTheProviderThatServesIt() {

        // given - the organization routes only the first domain, and this call adds the second
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        var linkedBaseProvider = "[" + routedIdpJson(BASE_ALIAS) + "]";

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, BASE_ALIAS);
        givenIdpAbsent(server, SECOND_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_ROUTING_FIRST_DOMAIN + "]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS))).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS) + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG1_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(linkedBaseProvider, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST)).andExpect(recordingCall())
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(idpUrlOf(SECOND_ALIAS) + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG1_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(linkedBaseProvider, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG1_LINK_URL)).andExpect(method(HttpMethod.POST)).andExpect(recordingCall())
                .andExpect(content().string("\"" + SECOND_ALIAS + "\"")).andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(ORG1_LINK_URL + "/" + SECOND_ALIAS)).andExpect(method(HttpMethod.PUT))
                .andExpect(recordingCall()).andRespond(withStatus(HttpStatus.NO_CONTENT));
        server.expect(requestTo(ORG1_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG1_ROUTING_FIRST_DOMAIN, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG1_URL)).andExpect(method(HttpMethod.PUT)).andExpect(recordingCall())
                .andExpect(capturingOrganizationDomains()).andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectRouteVerifiedHealthy(server, BASE_ALIAS);
        expectRouteVerifiedHealthy(server, SECOND_ALIAS);
        server.expect(requestTo(idpUrlOf(SECOND_ALIAS))).andExpect(method(HttpMethod.PUT)).andExpect(recordingCall())
                .andExpect(jsonPath("$.enabled").value(true)).andRespond(withStatus(HttpStatus.NO_CONTENT));

        // when
        adapter.upsertConnection(org1Spec(
                List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS), new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS)),
                List.of(), List.of(FIRST_DOMAIN, SECOND_DOMAIN)));

        // then - the base alias, already linked as MANAGED, is not linked again
        assertThat(callOrder).containsExactly("POST /admin/realms/axonia/identity-provider/instances",
                "POST /admin/realms/axonia/organizations/org1-id/identity-providers",
                "PUT /admin/realms/axonia/organizations/org1-id/identity-providers/" + SECOND_ALIAS,
                "PUT /admin/realms/axonia/organizations/org1-id",
                "PUT /admin/realms/axonia/identity-provider/instances/" + SECOND_ALIAS);
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain(FIRST_DOMAIN, false, BASE_ALIAS, true),
                new OrganizationDomain(SECOND_DOMAIN, false, SECOND_ALIAS, true));
        server.verify();
    }

    /**
     * A domain the customer removed must stop resolving to an identity provider. The Organization's domain list is
     * replaced wholesale, so the removed domain leaves it, and its binding with it; the provider that served it would
     * otherwise be left enabled, unrouted, nobody's, and still holding its members' federated identity links.
     *
     * <p>
     * The deletion is the last thing the call does, after a healthy verdict. It is the one irreversible step, and
     * nothing forces it earlier: by then the routing write has already taken the domain away from it.
     */
    @Test
    void upsertConnection_deletesTheProviderOfARouteTheConnectionNoLongerHas() {

        // given - the connection dropped acme.co.uk, so the union shrinks and the second alias is retired
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, BASE_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_ROUTING_BOTH_DOMAINS + "]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS))).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS) + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        expectProviderLinked(server, ORG1_LINK_URL, BASE_ALIAS);
        server.expect(requestTo(ORG1_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG1_ROUTING_BOTH_DOMAINS, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG1_URL)).andExpect(method(HttpMethod.PUT)).andExpect(recordingCall())
                .andExpect(capturingOrganizationDomains()).andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectRouteVerifiedHealthy(server, BASE_ALIAS);
        server.expect(requestTo(idpUrlOf(SECOND_ALIAS))).andExpect(method(HttpMethod.DELETE)).andExpect(recordingCall())
                .andRespond(withSuccess());

        // when
        adapter.upsertConnection(org1Spec(List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS)), List.of(SECOND_ALIAS),
                List.of(FIRST_DOMAIN)));

        // then - the destructive step runs last, after everything that could still fail
        assertThat(callOrder).containsExactly("PUT /admin/realms/axonia/organizations/org1-id",
                "DELETE /admin/realms/axonia/identity-provider/instances/" + SECOND_ALIAS);
        assertThat(writtenDomains()).containsExactly(new OrganizationDomain(FIRST_DOMAIN, false, BASE_ALIAS, true));
        server.verify();
    }

    /**
     * Deleting a retired provider is still part of the call that created the new ones, so its failure rolls the
     * caller's row back like any other, and the providers this call created are removed rather than left carrying a
     * domain the database does not record.
     */
    @Test
    void upsertConnection_aFailedRetiredDeletionRemovesTheProvidersThisCallCreated() {

        // given - the connection moves from a retired domain's alias to a new one
        var retiredAlias = "org1-acme--old-example";
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        var heldOrgJson = organizationJson("org1-id", "org1", unroutedDomain(FIRST_DOMAIN),
                routedDomain("old.example", retiredAlias));
        givenIdpAbsent(server, SECOND_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + heldOrgJson + "]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(idpUrlOf(SECOND_ALIAS) + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        expectProviderLinked(server, ORG1_LINK_URL, SECOND_ALIAS);
        expectOrganizationRerouted(server, ORG1_URL, heldOrgJson);
        expectRouteVerifiedHealthy(server, SECOND_ALIAS);
        expectProviderEnabled(server, idpUrlOf(SECOND_ALIAS));
        server.expect(requestTo(idpUrlOf(retiredAlias))).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        server.expect(requestTo(idpUrlOf(SECOND_ALIAS))).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when
        var thrown = catchThrowable(
                () -> adapter.upsertConnection(org1Spec(List.of(new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS)),
                        List.of(retiredAlias), List.of(FIRST_DOMAIN, SECOND_DOMAIN))));

        // then
        server.verify();
        assertThat(thrown).isInstanceOf(RestClientException.class).hasMessageContaining(retiredAlias);
        assertThat(thrown.getSuppressed()).isEmpty();
    }

    /**
     * A failed verification must leave the retired provider standing. Keycloak is not transactional with the caller's
     * database transaction: the rollback restores rows that still claim the removed domain, so a provider deleted on
     * the way to a failure is gone along with every {@code federated_identity} row on it, and nothing is left saying it
     * ever existed. Leaving it costs nothing - the routing write has already taken its domain away, so it routes
     * nobody.
     */
    @Test
    void upsertConnection_leavesARetiredProviderStandingWhenVerificationFails() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, BASE_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_ROUTING_BOTH_DOMAINS + "]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS))).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS) + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        expectProviderLinked(server, ORG1_LINK_URL, BASE_ALIAS);
        expectOrganizationRerouted(server, ORG1_URL, ORG1_ROUTING_BOTH_DOMAINS);
        // verification fails: the realm's user profile lost its groups declaration
        server.expect(requestTo(idpUrlOf(BASE_ALIAS) + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS) + "/mapper-types")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"attributes\":[{\"name\":\"username\"},{\"name\":\"email\"},"
                        + "{\"name\":\"displayName\"},{\"name\":\"picture\"}]}", MediaType.APPLICATION_JSON));
        // nothing further is registered: no DELETE of the retired alias, and no compensation of an update either

        // when / then
        assertThatThrownBy(() -> adapter.upsertConnection(org1Spec(List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS)),
                List.of(SECOND_ALIAS), List.of(FIRST_DOMAIN)))).isInstanceOf(BrokerVerificationException.class);
        server.verify();
    }

    /**
     * The ownership refusal is asked per alias, so a caller that owns its base alias is not thereby allowed to write an
     * alias derived for a domain it has never held. That alias can name a sibling connection's provider, and the PUT
     * would repoint the sibling's members at this connection's identity provider while their federated identity links
     * survived the swap.
     */
    @Test
    void upsertConnection_refusesAnExistingAliasTheCallerHasNeverHeldEvenWhileReusingItsOwnBaseAlias() {

        // given - the caller owns its base alias only; the derived alias already resolves to somebody's provider
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, BASE_ALIAS);
        givenIdpExists(server, SECOND_ALIAS);

        // when / then - nothing beyond the existence checks is registered, so the refusal must come before the
        // organization is touched and before either provider is written
        assertThatThrownBy(() -> adapter.upsertConnection(org1Spec(
                List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS), new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS)),
                List.of(), List.of(FIRST_DOMAIN, SECOND_DOMAIN), List.of(BASE_ALIAS))))
                .isInstanceOf(ConflictException.class).hasMessageContaining(SECOND_ALIAS)
                .hasMessageContaining("already in use");
        verifyNoIdpWasWritten(server);
    }

    /**
     * Two routes on one alias collapse into a single provider write. Reached only when two long domains truncate to the
     * same derived alias, as {@code SsoAliases.forDomain} records; the provider is written once, and the Organization
     * routes both domains to it.
     */
    @Test
    void plannedWrites_collapseTwoRoutesSharingOneAliasIntoOneProvider() {

        // when
        var writes = ProviderWrite.plannedFor(BASE_ALIAS,
                List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS), new BrokerRoute(SECOND_DOMAIN, BASE_ALIAS)));

        // then
        assertThat(writes).extracting(ProviderWrite::alias).containsExactly(BASE_ALIAS);
        assertThat(writes).extracting(ProviderWrite::domain).containsExactly(FIRST_DOMAIN);
    }

    /**
     * A retired alias the same call is about to write is never deleted, however the caller labelled it. Deleting and
     * recreating a live alias orphans every {@code federated_identity} row hanging off it, signing those members out
     * for good - the one outcome the whole permanent-alias rule exists to prevent.
     */
    @Test
    void upsertConnection_neverDeletesAnAliasItIsAboutToWrite() {

        // given - the caller names the connection's own base alias as retired, which it must not be taken at
        // its word for. No DELETE is registered, so any attempt at one fails the mock immediately.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpExists(server, BASE_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_ROUTING_FIRST_DOMAIN + "]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS))).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS) + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        expectProviderLinked(server, ORG1_LINK_URL, BASE_ALIAS);
        server.expect(requestTo(ORG1_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG1_ROUTING_FIRST_DOMAIN, MediaType.APPLICATION_JSON));
        expectRouteVerifiedHealthy(server, BASE_ALIAS);

        // when
        adapter.upsertConnection(org1Spec(List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS)), List.of(BASE_ALIAS),
                List.of(FIRST_DOMAIN)));

        // then
        server.verify();
    }

    /**
     * Every provider the failed call created is deleted, not just the first. A fan-out that created two and then failed
     * verification would otherwise leave the second behind: an enabled provider carrying a customer's email domain,
     * already linked to their organization, with no database row for anybody to find it by.
     */
    @Test
    void upsertConnection_deletesEveryProviderItCreatedWhenVerificationFails() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpAbsent(server, BASE_ALIAS);
        givenIdpAbsent(server, SECOND_ALIAS);
        server.expect(requestTo(ORG1_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG1_WITH_BOTH_DOMAINS + "]", MediaType.APPLICATION_JSON));
        expectRouteProvisioned(server, BASE_ALIAS);
        expectRouteProvisioned(server, SECOND_ALIAS);
        expectOrganizationRerouted(server, ORG1_URL, ORG1_WITH_BOTH_DOMAINS);
        // the first route's verification fails: the realm's user profile lost its groups declaration
        server.expect(requestTo(idpUrlOf(BASE_ALIAS) + "/mappers")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrlOf(BASE_ALIAS) + "/mapper-types")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET)).andRespond(
                withSuccess("{\"attributes\":[{\"name\":\"username\"},{\"name\":\"email\"},{\"name\":\"displayName\"},"
                        + "{\"name\":\"picture\"}]}", MediaType.APPLICATION_JSON));
        // compensating cleanup: the DELETE of each alias this call created, on the token already held
        server.expect(requestTo(idpUrlOf(BASE_ALIAS))).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());
        server.expect(requestTo(idpUrlOf(SECOND_ALIAS))).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());

        // when / then - the detail names the domain whose route failed, not merely the alias
        assertThatThrownBy(() -> adapter.upsertConnection(org1Spec(
                List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS), new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS)),
                List.of(), List.of(FIRST_DOMAIN, SECOND_DOMAIN)))).isInstanceOf(BrokerVerificationException.class)
                .hasMessageContaining(FIRST_DOMAIN).hasMessageContaining("groups");
        server.verify();
    }

    /**
     * The realm-global ownership refusal runs per alias, not only for the connection's first. An alias derived for a
     * second domain can collide with another tenant's provider exactly as a base alias can, and writing over it would
     * repoint their sign-in at this caller's identity provider.
     */
    @Test
    void upsertConnection_refusesTheWholeCallWhenASecondRoutesAliasIsAlreadyInUse() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        givenIdpAbsent(server, BASE_ALIAS);
        givenIdpExists(server, SECOND_ALIAS);

        // when / then - nothing beyond the two existence checks is registered, so the refusal must come before the
        // organization is created or re-domained, and before the first route's provider is written
        assertThatThrownBy(() -> adapter.upsertConnection(BrokerConnectionSpec.builder().organizationId("org1")
                .baseAlias(BASE_ALIAS)
                .routes(List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS),
                        new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS)))
                .protocol(SsoProtocol.OIDC).displayName("Acme")
                .organizationDomains(List.of(FIRST_DOMAIN, SECOND_DOMAIN)).provider(IdpProvider.GENERIC_OIDC)
                .providerConfig(Map.of("issuer", "https://idp.acme.example")).ownedAliases(List.of()).build()))
                .isInstanceOf(ConflictException.class).hasMessageContaining(SECOND_ALIAS)
                .hasMessageContaining("already in use");
        verifyNoIdpWasWritten(server);
    }

    /**
     * An empty alias list costs no admin-API call at all, not even the service-account token fetch. Both callers hit it
     * routinely now: an update whose verification failed created nothing to compensate, and most upserts retire no
     * alias. No expectation is registered, so a token fetch would fail the mock immediately.
     */
    @Test
    void removeConnection_makesNoAdminCallAtAllForAnEmptyAliasList() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        // when
        adapter.removeConnection("default", List.of());

        // then
        server.verify();
    }

    /** A spec is unusable without the base alias: it is the provider a connection with no routable domain gets. */
    @Test
    void brokerConnectionSpec_refusesAMissingBaseAlias() {

        // given
        var blank = specBuilderWithBaseAlias(" ");
        var absent = specBuilderWithBaseAlias(null);

        // then
        assertThatThrownBy(blank::build).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("base alias");
        assertThatThrownBy(absent::build).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("base alias");
    }

    private static BrokerConnectionSpec.BrokerConnectionSpecBuilder specBuilderWithBaseAlias(String baseAlias) {
        return BrokerConnectionSpec.builder().organizationId("org1").baseAlias(baseAlias)
                .routes(List.of(new BrokerRoute(FIRST_DOMAIN, BASE_ALIAS))).protocol(SsoProtocol.OIDC)
                .displayName("Acme").organizationDomains(List.of(FIRST_DOMAIN)).provider(IdpProvider.GENERIC_OIDC)
                .providerConfig(Map.of());
    }

    /** Retired aliases are optional, and a caller that names none must not have to say so. */
    @Test
    void brokerConnectionSpec_defaultsRetiredAliasesToNone() {

        // then
        assertThat(specFor("acme-okta", SsoProtocol.OIDC, "Acme", Map.of()).retiredAliases()).isEmpty();
    }

}
