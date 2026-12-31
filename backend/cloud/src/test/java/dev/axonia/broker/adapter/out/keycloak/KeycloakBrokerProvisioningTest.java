package dev.axonia.broker.adapter.out.keycloak;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerConnectionSpec;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.OrganizationDomain;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Covers the provisioning corrections that a real Microsoft Entra login proved were missing: the complete SAML config,
 * the organization binding, the organization's real email domain, and the hidden login button.
 *
 * <p>
 * Each expectation here corresponds to something that was verified by hand against a live Keycloak 26.6 during the
 * tenant walk. Where Keycloak's behaviour is surprising - the bare-string link body, {@code hideOnLogin} being a
 * top-level field, the organization update needing the whole representation - the test says so, because the surprising
 * shape is exactly what a future refactor would "simplify" back into a broken one.
 */
class KeycloakBrokerProvisioningTest {

    private static final String BASE_URL = "http://kc";
    private static final String REALM = "axonia";
    private static final String SP_ENTITY_ID = BASE_URL + "/realms/" + REALM;
    private static final String ADMIN = BASE_URL + "/admin/realms/" + REALM;
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String ORG_SEARCH_URL = ADMIN + "/organizations?q=alias:default";
    private static final String ORG_URL = ADMIN + "/organizations/org-1";
    private static final String ORG_LINK_URL = ORG_URL + "/identity-providers";
    private static final String ALIAS = "acme-saml";
    private static final String IDP_URL = ADMIN + "/identity-provider/instances/" + ALIAS;
    private static final String IDP_BASE_URL = ADMIN + "/identity-provider/instances";
    private static final String MAPPERS_URL = IDP_URL + "/mappers";
    private static final String MAPPER_TYPES_URL = IDP_URL + "/mapper-types";
    private static final String PROFILE_URL = ADMIN + "/users/profile";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final String TOKEN_JSON = "{\"access_token\":\"tok\",\"token_type\":\"Bearer\",\"expires_in\":300}";
    private static final String REAL_DOMAIN = "acme.example";

    /** An organization still carrying the synthetic domain enterprise provisioning seeds it with. */
    private static final String ORG_WITH_PLACEHOLDER_DOMAIN = """
            {"id":"org-1","name":"default","alias":"default","domains":[{"name":"acme.hub.invalid"}]}""";
    private static final String ORG_WITH_REAL_DOMAIN = """
            {"id":"org-1","name":"default","alias":"default","domains":[{"name":"acme.example","verified":false}]}""";
    /** Since Keycloak 26.8 routing is the Organization's: the domain names its provider and redirects to it. */
    private static final String ORG_ROUTING_THE_REAL_DOMAIN = """
            {"id":"org-1","name":"default","alias":"default","domains":[{"name":"acme.example","verified":false,
             "identityProviderAlias":"acme-saml","autoRedirect":true}]}""";

    private static final String SAML_MAPPERS_JSON = """
            [
             {"id":"m1","name":"email-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"email","attribute.name":"email"}},
             {"id":"m2","name":"display-name-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"displayName","attribute.name":"name"}},
             {"id":"m3","name":"groups-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"groups","attribute.name":"groups"}}
            ]""";
    private static final String ENTRA_MAPPERS_JSON = """
            [
             {"id":"m1","name":"email-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"email",
               "attribute.name":"http://schemas.xmlsoap.org/ws/2005/05/identity/claims/emailaddress"}},
             {"id":"m2","name":"first-name-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"firstName",
               "attribute.name":"http://schemas.xmlsoap.org/ws/2005/05/identity/claims/givenname"}},
             {"id":"m3","name":"last-name-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"lastName",
               "attribute.name":"http://schemas.xmlsoap.org/ws/2005/05/identity/claims/surname"}},
             {"id":"m4","name":"groups-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"IMPORT","user.attribute":"groups",
               "attribute.name":"http://schemas.microsoft.com/ws/2008/06/identity/claims/groups"}},
             {"id":"m5","name":"entra-tid-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"entra_tid",
               "attribute.name":"http://schemas.microsoft.com/identity/claims/tenantid"}}
            ]""";
    private static final String SUPPORTED_TYPES_JSON = "{\"saml-user-attribute-idp-mapper\":{}}";
    private static final String PROFILE_JSON = """
            {"attributes":[{"name":"email"},{"name":"displayName"},{"name":"firstName"},{"name":"lastName"},
             {"name":"groups","multivalued":true},{"name":"entra_tid"}]}""";

    /** A provider representation that satisfies every configuration assertion verification makes. */
    private static final String HEALTHY_SAML_IDP_JSON = """
            {"alias":"acme-saml","hideOnLogin":true,
             "organizationLinks":[{"organizationId":"org-1","autoMembership":true,"membershipType":"MANAGED"}],
             "config":{"validateSignature":"true","wantAssertionsSigned":"true","postBindingResponse":"true",
               "postBindingAuthnRequest":"true","entityId":"http://kc/realms/axonia",
               "idpEntityId":"https://sts.windows.net/tenant/","signingCertificate":"MIIBcert",
               "nameIDPolicyFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress",
               "axonia.connection":"acme-saml"}}""";

    private static KeycloakGroupsProperties props() {
        return new KeycloakGroupsProperties(BASE_URL, REALM, "admin-cli", "secret");
    }

    private static KeycloakIdentityBrokerAdapter adapterOn(RestClient.Builder builder) {
        return new KeycloakIdentityBrokerAdapter(KeycloakAdminClients.on(builder, props()), props());
    }

    private static BrokerConnectionSpec samlSpec(IdpProvider provider) {
        return samlSpec(provider, List.of(REAL_DOMAIN));
    }

    private static BrokerConnectionSpec samlSpec(IdpProvider provider, List<String> emailDomains) {
        var routes = emailDomains.isEmpty()
                ? List.<BrokerRoute>of()
                : List.of(new BrokerRoute(emailDomains.getFirst(), ALIAS));
        return BrokerConnectionSpec.builder().organizationId("default").baseAlias(ALIAS).routes(routes)
                .protocol(SsoProtocol.SAML).displayName("Acme SAML").organizationDomains(emailDomains)
                .provider(provider)
                .providerConfig(Map.of("idpEntityId", "https://sts.windows.net/tenant/", "singleSignOnServiceUrl",
                        "https://login.microsoftonline.com/tenant/saml2", "validateSignature", "true"))
                .build();
    }

    // -------------------------------------------------------------------------
    // Expectation helpers - the full upsert call sequence, in order
    // -------------------------------------------------------------------------

    private static void expectToken(MockRestServiceServer server) {
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    }

    /**
     * Finding an existing Organization is all {@code ensure} does: its domains are routed later, once the providers
     * they bind to are linked, because Keycloak 26.8 refuses to bind a domain to a provider that is not.
     */
    private static void expectOrganizationLookup(MockRestServiceServer server, String orgJson) {
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + orgJson + "]", MediaType.APPLICATION_JSON));
    }

    /** The routing read after every link, and the write binding the real domain to this connection's provider. */
    private static void expectRealDomainRouted(MockRestServiceServer server, String orgJson) {
        server.expect(requestTo(ORG_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(orgJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_URL)).andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.domains.length()").value(1))
                .andExpect(jsonPath("$.domains[0].name").value(REAL_DOMAIN))
                .andExpect(jsonPath("$.domains[0].identityProviderAlias").value(ALIAS))
                .andExpect(jsonPath("$.domains[0].autoRedirect").value(true))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
    }

    /**
     * The existence check the adapter runs before touching the organization at all, so a refused create has no
     * organization side effect. Registered first in every test below, ahead of {@link #expectOrganizationLookup}.
     */
    private static void expectIdpAbsent(MockRestServiceServer server) {
        server.expect(requestTo(IDP_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
    }

    private static void expectIdpCreate(MockRestServiceServer server) {
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
    }

    private static void expectMapperCreates(MockRestServiceServer server, int count) {
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        for (var i = 0; i < count; i++) {
            server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.POST))
                    .andRespond(withStatus(HttpStatus.CREATED));
        }
    }

    private static void expectOrganizationLink(MockRestServiceServer server) {
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectManagedLinkSettings(server);
    }

    /**
     * Keycloak 26.8 creates a link UNMANAGED, so provisioning writes the settings every pre-26.8 link was migrated to.
     */
    private static void expectManagedLinkSettings(MockRestServiceServer server) {
        server.expect(requestTo(ORG_LINK_URL + "/" + ALIAS)).andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.autoMembership").value(true))
                .andExpect(jsonPath("$.membershipType").value("MANAGED")).andRespond(withStatus(HttpStatus.NO_CONTENT));
    }

    /** What every create ends with: the provider reads as provisioning wrote it, and only then signs anybody in. */
    private static void expectHealthyVerificationThenEnabled(MockRestServiceServer server, String mappersJson) {
        expectHealthyVerification(server, mappersJson);
        server.expect(requestTo(IDP_URL)).andExpect(method(HttpMethod.PUT)).andExpect(jsonPath("$.enabled").value(true))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
    }

    private static void expectHealthyVerification(MockRestServiceServer server, String mappersJson) {
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(mappersJson, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(HEALTHY_SAML_IDP_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG_ROUTING_THE_REAL_DOMAIN + "]", MediaType.APPLICATION_JSON));
    }

    // -------------------------------------------------------------------------
    // Identity provider body
    // -------------------------------------------------------------------------

    @Test
    void samlIdpCarriesAxoniasOwnEntityIdAndLeavesRoutingToTheOrganization() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_REAL_DOMAIN);
        // entityId is axonia's realm URL, NOT the customer's - the customer's travels as idpEntityId untouched.
        // Neither retired routing key is written: measured against a live Keycloak 26.8.0, both are stored verbatim
        // and route nobody. What selects this provider for a matching address is the Organization's domain binding.
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.config.entityId").value(SP_ENTITY_ID))
                .andExpect(jsonPath("$.config.idpEntityId").value("https://sts.windows.net/tenant/"))
                .andExpect(jsonPath("$.config['kc.org.domain']").doesNotExist())
                .andExpect(jsonPath("$.config['kc.org.broker.redirect.mode.email-matches']").doesNotExist())
                .andRespond(withStatus(HttpStatus.CREATED));
        expectMapperCreates(server, 3);
        expectOrganizationLink(server);
        expectRealDomainRouted(server, ORG_WITH_REAL_DOMAIN);
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML));

        // then
        server.verify();
    }

    @Test
    void brokeredIdpIsHiddenFromTheSharedLoginPage() {

        // given - hideOnLogin is a TOP-LEVEL field on the representation. Verified live against Keycloak 26.6: a
        // config.hideOnLoginPage key is accepted with 201 and then silently dropped, so it would hide nothing. On a
        // login page shared by every tenant an unhidden button advertises every customer to every visitor.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_REAL_DOMAIN);
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.hideOnLogin").value(true))
                .andExpect(jsonPath("$.config.hideOnLoginPage").doesNotExist())
                .andRespond(withStatus(HttpStatus.CREATED));
        expectMapperCreates(server, 3);
        expectOrganizationLink(server);
        expectRealDomainRouted(server, ORG_WITH_REAL_DOMAIN);
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML));

        // then
        server.verify();
    }

    // -------------------------------------------------------------------------
    // Organization link
    // -------------------------------------------------------------------------

    @Test
    void organizationLinkBodyIsABareJsonStringNotAnObject() {

        // given - verified live against Keycloak 26.6: {"alias":"acme-saml"} is rejected with
        // 400 "Identity provider not found with the given alias"; the bare string returns 204.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_REAL_DOMAIN);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().string("\"" + ALIAS + "\"")).andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectManagedLinkSettings(server);
        expectRealDomainRouted(server, ORG_WITH_REAL_DOMAIN);
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML));

        // then
        server.verify();
    }

    @Test
    void aFailedOrganizationLinkIsFatal() {

        // given - a tolerated 400 here is what hid the object-shaped body for the entire life of the feature: every
        // link failed, nothing was ever bound to an organization, and the connection still reported healthy.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_REAL_DOMAIN);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));
        // the provider this call created is deleted again rather than left standing unlinked
        server.expect(requestTo(IDP_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // then
        assertThatThrownBy(() -> adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML)))
                .isInstanceOf(RestClientException.class).hasMessageContaining("identity-providers")
                .hasMessageContaining(ALIAS);
        server.verify();
    }

    @Test
    void anAlreadyManagedLinkIsDetectedByReadingTheOrganizationNotByAStatusCode() {

        // given - the organization already lists this provider, linked MANAGED with auto-membership, so neither the
        // link POST nor the settings PUT is attempted
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_REAL_DOMAIN);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(linkedProvider("MANAGED"), MediaType.APPLICATION_JSON));
        // No link POST or PUT is registered. MockRestServiceServer matches expectations in order and fails any request
        // it holds no expectation for, so an attempted write here fails the test against the next expectation instead.
        expectRealDomainRouted(server, ORG_WITH_REAL_DOMAIN);
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML));

        // then
        server.verify();
    }

    /**
     * A link Keycloak 26.8 created through the admin API defaults to UNMANAGED, and every link this class wrote before
     * the upgrade is MANAGED only because the migration made it so. An existing UNMANAGED link is therefore settled by
     * writing the settings alone: posting the link again would answer 409.
     */
    @Test
    void anUnmanagedLinkIsMadeManagedWithoutBeingCreatedAgain() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_REAL_DOMAIN);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        server.expect(requestTo(ORG_LINK_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(linkedProvider("UNMANAGED"), MediaType.APPLICATION_JSON));
        expectManagedLinkSettings(server);
        expectRealDomainRouted(server, ORG_WITH_REAL_DOMAIN);
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML));

        // then
        server.verify();
    }

    /** The organization's identity-provider listing, holding this connection's provider linked with these settings. */
    private static String linkedProvider(String membershipType) {
        return "[{\"alias\":\"" + ALIAS + "\",\"organizationLinks\":[{\"organizationId\":\"org-1\","
                + "\"autoMembership\":true,\"membershipType\":\"" + membershipType + "\"}]}]";
    }

    // -------------------------------------------------------------------------
    // Organization domains
    // -------------------------------------------------------------------------

    /** The routing read after every link, and the routing write that follows it, captured for the test to read. */
    private static List<String> expectRoutingWrite(MockRestServiceServer server, String orgJson) {
        server.expect(requestTo(ORG_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(orgJson, MediaType.APPLICATION_JSON));
        var putBodies = new ArrayList<String>();
        server.expect(requestTo(ORG_URL)).andExpect(method(HttpMethod.PUT))
                .andExpect(request -> putBodies.add(((MockClientHttpRequest) request).getBodyAsString()))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        return putBodies;
    }

    /** The domains a routing write sent, read the way Keycloak reports them back. */
    private static List<OrganizationDomain> domainsIn(String organizationJson) {
        return OrganizationDomain.of(JSON.readValue(organizationJson, new TypeReference<Map<String, Object>>() {
        }));
    }

    @Test
    void anExistingOrganizationsPlaceholderDomainIsReplacedWithTheRealOne() {

        // given - enterprise provisioning seeds a new organization with <slug>.hub.invalid because no real domain is
        // known yet. Returning the existing organization untouched left that placeholder forever, and Keycloak cannot
        // route by an email domain nobody has. The update re-sends the WHOLE representation: verified live, a body
        // carrying only "domains" is rejected with 409 because the omitted name and alias are not left unchanged.
        // It runs after the link: Keycloak 26.8 refuses to bind a domain to a provider not linked to the Organization.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_PLACEHOLDER_DOMAIN);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        expectOrganizationLink(server);
        server.expect(requestTo(ORG_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_PLACEHOLDER_DOMAIN, MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_URL)).andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.domains[0].name").value(REAL_DOMAIN))
                .andExpect(jsonPath("$.domains[0].identityProviderAlias").value(ALIAS))
                .andExpect(jsonPath("$.domains[0].autoRedirect").value(true))
                .andExpect(jsonPath("$.domains.length()").value(1)).andExpect(jsonPath("$.name").value("default"))
                .andExpect(jsonPath("$.alias").value("default")).andRespond(withStatus(HttpStatus.NO_CONTENT));
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML));

        // then
        server.verify();
    }

    @Test
    void anOrganizationAlreadyRoutingTheRealDomainIsNotRewritten() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_ROUTING_THE_REAL_DOMAIN);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        expectOrganizationLink(server);
        server.expect(requestTo(ORG_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_ROUTING_THE_REAL_DOMAIN, MediaType.APPLICATION_JSON));
        // No PUT is registered: an attempted domain rewrite fails against the next expectation.
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML));

        // then
        server.verify();
    }

    /**
     * An EMPTY {@code organizationDomains} never blanks the Organization's domain list: other connections may be
     * routing by it, and a connection declaring none of its own has no say over them. It keeps every name the
     * Organization holds, and still decides its own part of their routing - the half that changed when Keycloak 26.8
     * moved the binding onto the domain. The route's domain is bound to this connection's provider, a sibling
     * connection's binding is carried across untouched, and a domain still bound to this connection's provider that it
     * no longer routes is unbound, or it would go on signing people in through a provider nothing routes to.
     */
    @Test
    void anEmptyOrganizationDomainsKeepsEveryHeldNameAndStillRoutesOnlyThisConnectionsPart() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        var held = """
                {"id":"org-1","name":"default","alias":"default","domains":[
                 {"name":"acme.example","verified":true},
                 {"name":"sibling.example","verified":true,"identityProviderAlias":"acme-okta","autoRedirect":true},
                 {"name":"stale.example","verified":false,"identityProviderAlias":"acme-saml","autoRedirect":true}]}""";

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, held);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        expectOrganizationLink(server);
        var putBodies = expectRoutingWrite(server, held);
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(BrokerConnectionSpec.builder().organizationId("default").baseAlias(ALIAS)
                .routes(List.of(new BrokerRoute(REAL_DOMAIN, ALIAS))).protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").organizationDomains(List.of()).provedByRecord(Set.of(REAL_DOMAIN))
                .provider(IdpProvider.GENERIC_SAML)
                .providerConfig(Map.of("idpEntityId", "https://sts.windows.net/tenant/", "singleSignOnServiceUrl",
                        "https://login.microsoftonline.com/tenant/saml2", "validateSignature", "true"))
                .build());

        // then
        server.verify();
        assertThat(putBodies).hasSize(1);
        assertThat(domainsIn(putBodies.getFirst())).containsExactly(
                new OrganizationDomain(REAL_DOMAIN, true, ALIAS, true),
                new OrganizationDomain("sibling.example", false, "acme-okta", true),
                new OrganizationDomain("stale.example", false, null, false));
    }

    @Test
    void routeWritesTheAuthoritativeUnionRatherThanOneConnectionsDomains() {

        // given an Organization already carrying another connection's domain, routed to that connection's provider
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        var secondDomain = "second.example";
        var held = """
                {"id":"org-1","name":"default","alias":"default","domains":[
                 {"name":"second.example","verified":true,"identityProviderAlias":"acme-okta","autoRedirect":true}]}""";

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, held);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        expectOrganizationLink(server);
        // when this connection is written, and the caller supplies the union of both domains, the other connection's
        // domain must survive the write with its binding. Dropping a domain from the list is how it stops routing,
        // so a write of only this connection's domain would silently unroute the other one.
        var putBodies = expectRoutingWrite(server, held);
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML, List.of(REAL_DOMAIN, secondDomain)));

        // then
        server.verify();
        assertThat(putBodies).hasSize(1);
        assertThat(domainsIn(putBodies.getFirst())).containsExactly(
                new OrganizationDomain(REAL_DOMAIN, false, ALIAS, true),
                new OrganizationDomain(secondDomain, false, "acme-okta", true));
    }

    @Test
    void routeDropsADomainTheCustomerRemovedRatherThanMergingItBackIn() {

        // given an Organization whose stored domains still include one that has since been removed from every
        // connection. A superset fixture cannot tell a correct wholesale write apart from an additive merge - both
        // produce the same body when the caller's list only adds domains. This fixture makes the caller's list
        // OMIT a domain the Organization currently has, which is the one case where the two implementations
        // diverge: a merge would find the removed domain still present on the fetched representation and write it
        // right back, so the domain could never actually leave.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        var secondDomain = "second.example";
        var removedDomain = "old.example";
        var orgWithARemovedDomain = """
                {"id":"org-1","name":"default","alias":"default",
                 "domains":[{"name":"%s"},{"name":"%s"}]}""".formatted(removedDomain, REAL_DOMAIN);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, orgWithARemovedDomain);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        expectOrganizationLink(server);
        var putBodies = expectRoutingWrite(server, orgWithARemovedDomain);
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when the caller supplies the union WITHOUT the removed domain
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML, List.of(REAL_DOMAIN, secondDomain)));

        // then the removed domain never reappears in the write
        server.verify();
        assertThat(putBodies).hasSize(1);
        assertThat(putBodies.getFirst()).contains(REAL_DOMAIN).contains(secondDomain).doesNotContain(removedDomain);
    }

    /**
     * A connection with no routable domain still has to be provisioned, because creating it is what proves the
     * customer's credentials, mapper set, signature validation and entity ids are right. Provisioning nothing would
     * report a broken connection healthy and defer the failure until whichever day a domain of theirs is verified.
     *
     * <p>
     * It is also the only thing that clears the routing off a connection whose last domain lost verification: skipping
     * the write leaves the Organization's domain bound to a provider for a domain the customer no longer owns.
     */
    @Test
    void aConnectionWithNoRoutableDomainStillProvisionsItsBaseAliasWithoutAnyRouting() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        var idpWithoutRoutingKeys = """
                {"alias":"acme-saml","hideOnLogin":true,
                 "organizationLinks":[{"organizationId":"org-1","autoMembership":true,"membershipType":"MANAGED"}],
                 "config":{"validateSignature":"true","wantAssertionsSigned":"true","postBindingResponse":"true",
                   "postBindingAuthnRequest":"true","entityId":"http://kc/realms/axonia",
                   "idpEntityId":"https://sts.windows.net/tenant/","signingCertificate":"MIIBcert",
                   "nameIDPolicyFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress",
                   "axonia.connection":"acme-saml"}}""";

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_PLACEHOLDER_DOMAIN);
        // The provider is written under the connection's base alias, carrying its full SAML configuration and
        // neither retired routing key. axonia.connection is written regardless - this unrouted base-alias provider is
        // the alias every pre-existing member of the connection is federated on, so it needs the marker as much as a
        // routed one does.
        server.expect(requestTo(IDP_BASE_URL)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.alias").value(ALIAS))
                .andExpect(jsonPath("$.config.entityId").value(SP_ENTITY_ID))
                .andExpect(jsonPath("$.config['kc.org.domain']").doesNotExist())
                .andExpect(jsonPath("$.config['kc.org.broker.redirect.mode.email-matches']").doesNotExist())
                .andExpect(jsonPath("$.config['axonia.connection']").value(ALIAS))
                .andRespond(withStatus(HttpStatus.CREATED));
        expectMapperCreates(server, 3);
        expectOrganizationLink(server);
        // organizationDomains is empty and the placeholder is bound to nobody, so routing reads the organization and
        // finds nothing to write: no PUT is registered.
        server.expect(requestTo(ORG_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ORG_WITH_PLACEHOLDER_DOMAIN, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SAML_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(idpWithoutRoutingKeys, MediaType.APPLICATION_JSON));
        // Verification reads the organization for a provider routing no domain too: nothing may still route to it.
        server.expect(requestTo(ORG_SEARCH_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + ORG_WITH_PLACEHOLDER_DOMAIN + "]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(IDP_URL)).andExpect(method(HttpMethod.PUT)).andExpect(jsonPath("$.enabled").value(true))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML, List.of()));

        // then
        server.verify();
    }

    @Test
    void aBodilessOrganizationReadFailsTheUpsertRatherThanSilentlySkippingRouting() {

        // given - the admin API answers the routing read with 204 and no body. Continuing would leave the organization
        // still holding the placeholder domain, bound to nothing, under a green badge.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_PLACEHOLDER_DOMAIN);
        expectIdpCreate(server);
        expectMapperCreates(server, 3);
        expectOrganizationLink(server);
        server.expect(requestTo(ORG_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        // The provider this call created is deleted again, and nothing else is registered: the upsert aborts here.
        server.expect(requestTo(IDP_URL)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        // when / then
        assertThatThrownBy(() -> adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML)))
                .isInstanceOf(RestClientException.class).hasMessageContaining("org-1").hasMessageContaining("no body");
        server.verify();
    }

    // -------------------------------------------------------------------------
    // Provider-aware attribute mappers
    // -------------------------------------------------------------------------

    @Test
    void entraSamlMappersReadTheMicrosoftClaimUrisAndImportTheNativeNameFields() {

        // given - Entra asserts fully-qualified claim types, never the short names a generic SAML IdP uses. Reading
        // short names matched nothing, so a customer had to re-declare every claim with an empty namespace, and
        // getting it wrong produced a SUCCESSFUL login with an empty profile.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);
        var ws = "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/";

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_REAL_DOMAIN);
        expectIdpCreate(server);
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("email-importer"))
                .andExpect(jsonPath("$.config['attribute.name']").value(ws + "emailaddress"))
                .andExpect(jsonPath("$.config['user.attribute']").value("email"))
                .andExpect(jsonPath("$.config.syncMode").value("IMPORT")).andRespond(withStatus(HttpStatus.CREATED));
        // givenname and surname import into Keycloak's NATIVE firstName / lastName, which Entra always sends
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("first-name-importer"))
                .andExpect(jsonPath("$.config['attribute.name']").value(ws + "givenname"))
                .andExpect(jsonPath("$.config['user.attribute']").value("firstName"))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("last-name-importer"))
                .andExpect(jsonPath("$.config['attribute.name']").value(ws + "surname"))
                .andExpect(jsonPath("$.config['user.attribute']").value("lastName"))
                .andRespond(withStatus(HttpStatus.CREATED));
        // groups come from Microsoft's own namespace, not the ws-identity one used for the name claims
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("groups-importer"))
                .andExpect(jsonPath("$.config['attribute.name']")
                        .value("http://schemas.microsoft.com/ws/2008/06/identity/claims/groups"))
                .andExpect(jsonPath("$.config.syncMode").value("IMPORT")).andRespond(withStatus(HttpStatus.CREATED));
        // the directory id Entra puts on every assertion, into the same user attribute the OIDC importer fills, so the
        // one client protocol mapper emits it whichever protocol it arrived by
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("entra-tid-importer"))
                .andExpect(jsonPath("$.identityProviderMapper").value("saml-user-attribute-idp-mapper"))
                .andExpect(jsonPath("$.config['attribute.name']")
                        .value("http://schemas.microsoft.com/identity/claims/tenantid"))
                .andExpect(jsonPath("$.config['user.attribute']").value("entra_tid"))
                .andExpect(jsonPath("$.config.syncMode").value("FORCE")).andRespond(withStatus(HttpStatus.CREATED));
        expectOrganizationLink(server);
        expectRealDomainRouted(server, ORG_WITH_REAL_DOMAIN);
        expectHealthyVerificationThenEnabled(server, ENTRA_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.ENTRA));

        // then
        server.verify();
    }

    @Test
    void entraConnectionsDoNotMapDisplayNameBecauseForceWouldBlankItOnEveryLogin() {

        // given - Keycloak's SAML UserAttributeMapper treats a CUSTOM attribute and a NATIVE field differently when
        // the source claim is absent. For a custom attribute such as displayName it computes an empty value list and
        // calls setAttribute(attribute, []), wiping the stored value; native firstName/lastName/email go through
        // setIfNotEmptyAndDifferent, which skips an empty list. Under FORCE that runs on EVERY login, and Entra sends
        // no display-name claim at all - so a FORCE displayName mapper would blank the member's name each sign-in.
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_REAL_DOMAIN);
        expectIdpCreate(server);
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        var postedNames = new ArrayList<String>();
        for (var i = 0; i < 5; i++) {
            server.expect(requestTo(MAPPERS_URL))
                    .andExpect(request -> postedNames.add(((MockClientHttpRequest) request).getBodyAsString()))
                    .andRespond(withStatus(HttpStatus.CREATED));
        }
        expectOrganizationLink(server);
        expectRealDomainRouted(server, ORG_WITH_REAL_DOMAIN);
        expectHealthyVerificationThenEnabled(server, ENTRA_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.ENTRA));

        // then
        server.verify();
        assertThat(postedNames).noneMatch(body -> body.contains("displayName"));
    }

    @Test
    void genericSamlKeepsTheShortClaimNamesAndTheDisplayNameMapper() {

        // given - only Entra gets the Microsoft URIs; a generic SAML IdP is unchanged
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var adapter = adapterOn(builder);

        expectToken(server);
        expectIdpAbsent(server);
        expectOrganizationLookup(server, ORG_WITH_REAL_DOMAIN);
        expectIdpCreate(server);
        server.expect(requestTo(MAPPERS_URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("email-importer"))
                .andExpect(jsonPath("$.config['attribute.name']").value("email"))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("display-name-importer"))
                .andExpect(jsonPath("$.config['user.attribute']").value("displayName"))
                .andRespond(withStatus(HttpStatus.CREATED));
        server.expect(requestTo(MAPPERS_URL)).andExpect(jsonPath("$.name").value("groups-importer"))
                .andExpect(jsonPath("$.config['attribute.name']").value("groups"))
                .andRespond(withStatus(HttpStatus.CREATED));
        expectOrganizationLink(server);
        expectRealDomainRouted(server, ORG_WITH_REAL_DOMAIN);
        expectHealthyVerificationThenEnabled(server, SAML_MAPPERS_JSON);

        // when
        adapter.upsertConnection(samlSpec(IdpProvider.GENERIC_SAML));

        // then
        server.verify();
    }
}
