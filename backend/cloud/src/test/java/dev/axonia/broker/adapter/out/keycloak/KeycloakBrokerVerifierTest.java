package dev.axonia.broker.adapter.out.keycloak;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheck;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheckSpec;
import dev.axonia.broker.configuration.KeycloakAdminClients;
import dev.axonia.broker.configuration.KeycloakGroupsProperties;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.identity.api.IdpProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Verification must assert the configuration a connection is supposed to carry, not merely that the identity provider
 * and its mappers exist.
 *
 * <p>
 * That single omission is why eight separate SAML defects shipped under a green "Verified" badge: a presence check
 * cannot see a missing organization binding, a placeholder email domain, disabled signature validation or a swapped
 * entity id. Every case below is one of those defects, reproduced as the state Keycloak would actually hold, and each
 * one must now come back UNHEALTHY with a detail that names the problem.
 */
class KeycloakBrokerVerifierTest {

    private static final String BASE_URL = "http://kc";
    private static final String REALM = "axonia";
    private static final String ADMIN = BASE_URL + "/admin/realms/" + REALM;
    private static final String TOKEN_ENDPOINT = BASE_URL + "/realms/" + REALM + "/protocol/openid-connect/token";
    private static final String ALIAS = "acme-saml";
    private static final String IDP_URL = ADMIN + "/identity-provider/instances/" + ALIAS;
    private static final String MAPPERS_URL = IDP_URL + "/mappers";
    private static final String MAPPER_TYPES_URL = IDP_URL + "/mapper-types";
    private static final String PROFILE_URL = ADMIN + "/users/profile";
    private static final String ORG_SEARCH_URL = ADMIN + "/organizations?q=alias:default";

    /** The federation-metadata address Keycloak is holding wherever a test puts it on the descriptor root. */
    private static final String DESCRIPTOR_URL = "https://idp.example/metadata";

    private static final String TOKEN_JSON = "{\"access_token\":\"tok\",\"token_type\":\"Bearer\",\"expires_in\":300}";
    private static final String SUPPORTED_TYPES_JSON = "{\"saml-user-attribute-idp-mapper\":{}}";
    private static final String PROFILE_JSON = """
            {"attributes":[{"name":"email"},{"name":"displayName"},{"name":"firstName"},{"name":"lastName"},
             {"name":"groups","multivalued":true}]}""";
    private static final String MAPPERS_JSON = """
            [
             {"id":"m1","name":"email-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"INHERIT","user.attribute":"email","attribute.name":"email"}},
             {"id":"m2","name":"display-name-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"displayName","attribute.name":"name"}},
             {"id":"m3","name":"groups-importer","identityProviderMapper":"saml-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"groups","attribute.name":"groups"}}
            ]""";

    /**
     * Since Keycloak 26.8 routing is the Organization's: each domain names the provider it sends an address to, and
     * {@code autoRedirect} is what sends it there.
     */
    private static final String ORG_WITH_REAL_DOMAIN = organizationWith(routed("acme.example", ALIAS));
    private static final String ORG_WITH_PLACEHOLDER_DOMAIN = organizationWith(unrouted("acme.hub.invalid"));

    /** The link provisioning writes: Keycloak 26.8's own default for a new link is UNMANAGED. */
    private static final String MANAGED_LINK = link(true, "MANAGED");

    private static String link(boolean autoMembership, String membershipType) {
        return "[{\"organizationId\":\"org-1\",\"autoMembership\":" + autoMembership + ",\"membershipType\":\""
                + membershipType + "\"}]";
    }

    private static String routed(String domain, String alias) {
        return domain(domain, alias, true);
    }

    private static String unrouted(String domain) {
        return "{\"name\":\"" + domain + "\",\"verified\":false}";
    }

    private static String domain(String domain, String alias, boolean autoRedirect) {
        return "{\"name\":\"" + domain + "\",\"verified\":false,\"identityProviderAlias\":\"" + alias
                + "\",\"autoRedirect\":" + autoRedirect + "}";
    }

    /** The organization listing {@code ?q=alias:default} answers with, holding these domains. */
    private static String organizationWith(String... domains) {
        return "[{\"id\":\"org-1\",\"name\":\"default\",\"alias\":\"default\",\"domains\":[" + String.join(",", domains)
                + "]}]";
    }

    /**
     * Keycloak's stored config for a correctly provisioned SAML connection. Individual tests take this apart one key at
     * a time so each assertion is pinned by a test that fails without it.
     */
    private static String samlConfig() {
        return samlConfig(new LinkedHashMap<>());
    }

    /** A single key overridden, or removed entirely when {@code overrideValue} is null. */
    private static String samlConfig(String overrideKey, String overrideValue) {
        var overrides = new LinkedHashMap<String, String>();
        overrides.put(overrideKey, overrideValue);
        return samlConfig(overrides);
    }

    private static String samlConfig(Map<String, String> overrides) {

        var config = new LinkedHashMap<String, String>();
        config.put("validateSignature", "true");
        config.put("wantAssertionsSigned", "true");
        config.put("postBindingResponse", "true");
        config.put("postBindingAuthnRequest", "true");
        config.put("entityId", BASE_URL + "/realms/" + REALM);
        config.put("idpEntityId", "https://sts.windows.net/tenant/");
        config.put("signingCertificate", "MIIBcert");
        config.put("nameIDPolicyFormat", "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress");
        config.put("axonia.connection", ALIAS);
        overrides.forEach((key, value) -> {
            if (value == null) {
                config.remove(key);
            } else {
                config.put(key, value);
            }
        });
        var entries = config.entrySet().stream().map(e -> "\"" + e.getKey() + "\":\"" + e.getValue() + "\"")
                .collect(Collectors.joining(","));
        return "{" + entries + "}";
    }

    private static String idpJson(String config) {
        return idpJsonFor(ALIAS, MANAGED_LINK, config);
    }

    /** A null {@code organizationLinks} leaves the key off the representation entirely. */
    private static String idpJsonFor(String alias, String organizationLinks, String config) {
        var links = organizationLinks == null ? "" : "\"organizationLinks\":" + organizationLinks + ",";
        return "{\"alias\":\"" + alias + "\"," + links + "\"config\":" + config + "}";
    }

    private static ConnectionCheckSpec checkSpec(List<BrokerRoute> routes) {
        return ConnectionCheckSpec.builder().organizationId("default").baseAlias(ALIAS).routes(routes)
                .protocol(SsoProtocol.SAML).provider(IdpProvider.GENERIC_SAML).build();
    }

    private static ConnectionCheckSpec singleRouteCheckSpec() {
        return checkSpec(List.of(new BrokerRoute("acme.example", ALIAS)));
    }

    /** Runs verification with a given stored provider representation and organization listing. */
    private static ConnectionCheck verifyWith(String idpJson, String organizationsJson) {
        return verifyWith(singleRouteCheckSpec(), idpJson,
                organizationsJson == null ? null : withSuccess(organizationsJson, MediaType.APPLICATION_JSON));
    }

    /**
     * The organization listing is read whenever the provider is present, because the provider's link and the
     * Organization's domains are judged together. A null {@code organizationsResponse} answers it with
     * {@link #ORG_WITH_REAL_DOMAIN}, for the tests whose violation lies in the provider itself.
     */
    private static ConnectionCheck verifyWith(ConnectionCheckSpec spec, String idpJson,
            ResponseCreator organizationsResponse) {

        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var props = new KeycloakGroupsProperties(BASE_URL, REALM, "admin-cli", "secret");
        var adapter = new KeycloakIdentityBrokerAdapter(KeycloakAdminClients.on(builder, props), props);

        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPERS_URL)).andRespond(withSuccess(MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(MAPPER_TYPES_URL))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        if (idpJson == null) {
            server.expect(requestTo(IDP_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        } else {
            server.expect(requestTo(IDP_URL)).andRespond(withSuccess(idpJson, MediaType.APPLICATION_JSON));
        }
        if (idpJson != null) {
            server.expect(requestTo(ORG_SEARCH_URL))
                    .andRespond(organizationsResponse != null
                            ? organizationsResponse
                            : withSuccess(ORG_WITH_REAL_DOMAIN, MediaType.APPLICATION_JSON));
        }
        var check = adapter.verifyConnection(spec);
        server.verify();
        return check;
    }

    // -------------------------------------------------------------------------
    // The happy path
    // -------------------------------------------------------------------------

    @Test
    void healthyWhenEveryProvisionedKeyIsPresentAndCorrect() {

        // when
        var check = verifyWith(idpJson(samlConfig()), ORG_WITH_REAL_DOMAIN);

        // then
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();
        assertThat(check.detail()).isNull();
    }

    // -------------------------------------------------------------------------
    // Organization binding and routing
    // -------------------------------------------------------------------------

    @Test
    void unhealthyWhenTheProviderIsNotLinkedToAnOrganization() {

        // given - the defect the tolerated 400 on the org link produced: everything else is perfect, but nothing
        // ever bound the provider to its organization, so email-domain routing can never select it
        var check = verifyWith(idpJsonFor(ALIAS, null, samlConfig()), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("not linked to an organization");
    }

    @Test
    void unhealthyWhenTheProviderReportsAnEmptyListOfOrganizationLinks() {

        // when
        var check = verifyWith(idpJsonFor(ALIAS, "[]", samlConfig()), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("not linked to an organization");
    }

    /**
     * Keycloak 26.8 defaults a link created through the admin API to UNMANAGED, which is not what provisioning writes:
     * a member arriving through it would not join the Organization as a managed member.
     */
    @Test
    void unhealthyWhenTheProviderIsLinkedAsUnmanaged() {

        // when
        var check = verifyWith(idpJsonFor(ALIAS, link(true, "UNMANAGED"), samlConfig()), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).isEqualTo("acme.example: identity provider " + ALIAS
                + " is linked to its organization as UNMANAGED without the managed membership provisioning writes");
    }

    /**
     * A managed link to some other Organization says nothing about this connection's. For a provider routing a domain
     * the domain binding would also catch it, because Keycloak binds a domain only to a provider linked to the domain's
     * Organization; for a provider routing none, this is the only check that does.
     */
    @Test
    void unhealthyWhenTheProviderIsLinkedOnlyToAnotherOrganization() {

        // when
        var check = verifyWith(checkSpec(List.of()),
                idpJsonFor(ALIAS,
                        "[{\"organizationId\":\"org-2\",\"autoMembership\":true,\"membershipType\":\"MANAGED\"}]",
                        samlConfig()),
                withSuccess(organizationWith(unrouted("acme.example")), MediaType.APPLICATION_JSON));

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail())
                .isEqualTo("identity provider " + ALIAS + " is not linked to organization default (linked to [org-2])");
    }

    @Test
    void unhealthyWhenAManagedLinkLacksAutoMembership() {

        // when
        var check = verifyWith(idpJsonFor(ALIAS, link(false, "MANAGED"), samlConfig()), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("linked to its organization as MANAGED")
                .contains("without the managed membership");
    }

    // -------------------------------------------------------------------------
    // Connection marker
    // -------------------------------------------------------------------------

    @Test
    void aProviderWithoutTheConnectionMarkerIsUnhealthy() {

        // given - a provider whose axonia.connection is missing entirely. The Keycloak authenticator that reads this
        // key to recognise a sibling alias would find nothing, and a member arriving on it is created as a second
        // person instead of being linked to the one already federated on another alias of this same connection.
        var check = verifyWith(idpJson(samlConfig("axonia.connection", null)), null);

        // then - the detail names both the alias and the key, which is what an administrator needs to fix it
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains(ALIAS).contains("axonia.connection").contains("not set");
    }

    @Test
    void aProviderMarkedForAnotherConnectionIsUnhealthy() {

        // given - a wrong marker is worse than a missing one: it would make a member of this connection linkable
        // into a different customer's connection
        var check = verifyWith(idpJson(samlConfig("axonia.connection", "some-other-connection")), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains(ALIAS).contains("axonia.connection").contains("some-other-connection");
    }

    // -------------------------------------------------------------------------
    // Connection succession
    // -------------------------------------------------------------------------

    /** The window a customer opened, in the two forms the provider and the row hold it in. */
    private static final Instant WINDOW_END = Instant.parse("2026-12-01T00:00:00Z");

    private static final String PREDECESSOR = "acme-okta";

    /** What Keycloak holds on a provider under a succession, one key at a time taken apart by the tests below. */
    private static Map<String, String> successionKeys(String succeededDomain) {

        var keys = new LinkedHashMap<String, String>();
        keys.put("axonia.succeeds", PREDECESSOR);
        keys.put("axonia.succeeds.until", WINDOW_END.toString());
        if (succeededDomain != null) {
            keys.put("axonia.succeeds.domain", succeededDomain);
        }
        return keys;
    }

    /** A connection whose row declares a succession, with the route's own address rewrite or none. */
    private static ConnectionCheckSpec successionCheckSpec(String succeededDomain) {

        return ConnectionCheckSpec.builder().organizationId("default").baseAlias(ALIAS)
                .routes(List.of(new BrokerRoute("acme.example", ALIAS, succeededDomain))).protocol(SsoProtocol.SAML)
                .provider(IdpProvider.GENERIC_SAML).succeedsBaseAlias(PREDECESSOR).successionUntil(WINDOW_END).build();
    }

    /**
     * The dangerous direction, and the reason this rule exists rather than only its mirror. A provider still carrying a
     * succession the connection has closed goes on matching arrivals on an address after the customer ended the window
     * that authorised it: the relaxation outliving the decision behind it.
     */
    @Test
    void aProviderCarryingASuccessionTheConnectionHasNotDeclaredIsUnhealthy() {

        // when
        var check = verifyWith(singleRouteCheckSpec(), idpJson(samlConfig(successionKeys(null))), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains(ALIAS).contains("axonia.succeeds").contains("expected none");
    }

    /** The mirror: a declared window nobody wrote recognises no returning member at all. */
    @Test
    void aProviderMissingTheSuccessionItsConnectionDeclaresIsUnhealthy() {

        // when
        var check = verifyWith(successionCheckSpec(null), idpJson(samlConfig()), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("axonia.succeeds").contains("not set").contains(PREDECESSOR);
    }

    @Test
    void aProviderCarryingTheDeclaredSuccessionIsHealthy() {

        // when
        var check = verifyWith(successionCheckSpec(null), idpJson(samlConfig(successionKeys(null))),
                withSuccess(ORG_WITH_REAL_DOMAIN, MediaType.APPLICATION_JSON));

        // then
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();
    }

    /** A window Keycloak holds and the row does not is the same relaxation outliving its decision, one field down. */
    @Test
    void aProviderCarryingAWindowTheConnectionDoesNotDeclareIsUnhealthy() {

        // given
        var keys = successionKeys(null);
        keys.put("axonia.succeeds.until", "2027-06-01T00:00:00Z");

        // when
        var check = verifyWith(successionCheckSpec(null), idpJson(samlConfig(keys)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("axonia.succeeds.until").contains("2027-06-01T00:00:00Z");
    }

    /**
     * The address rewrite is per route, so what a provider must carry is its own route's. Missing, the authenticator
     * looks for the address the upstream asserted rather than the one the returning member actually holds.
     */
    @Test
    void aProviderMissingTheAddressRewriteItsRouteDeclaresIsUnhealthy() {

        // when
        var check = verifyWith(successionCheckSpec("old.example"), idpJson(samlConfig(successionKeys(null))), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("axonia.succeeds.domain").contains("old.example");
    }

    @Test
    void aProviderCarryingTheAddressRewriteItsRouteDeclaresIsHealthy() {

        // when
        var check = verifyWith(successionCheckSpec("old.example"), idpJson(samlConfig(successionKeys("old.example"))),
                withSuccess(ORG_WITH_REAL_DOMAIN, MediaType.APPLICATION_JSON));

        // then
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();
    }

    // -------------------------------------------------------------------------
    // SAML configuration
    // -------------------------------------------------------------------------

    @Test
    void unhealthyWhenSignatureValidationIsNotEnabled() {

        // given - the security-critical one. Left at Keycloak's default, an UNSIGNED assertion is accepted, so anyone
        // able to POST to the broker endpoint could be signed in as any user in the customer's domain.
        var check = verifyWith(idpJson(samlConfig("validateSignature", null)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("validateSignature").contains("not set");
    }

    @Test
    void unhealthyWhenAssertionsAreNotRequiredToBeSigned() {

        // when
        var check = verifyWith(idpJson(samlConfig("wantAssertionsSigned", "false")), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("wantAssertionsSigned");
    }

    @Test
    void unhealthyWhenThePostBindingsAreNotSet() {

        // given - Entra rejects the redirect binding with AADSTS750032
        var check = verifyWith(idpJson(samlConfig("postBindingResponse", null)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("postBindingResponse");
    }

    @Test
    void unhealthyWhenTheAuthnRequestPostBindingIsNotSet() {

        // when
        var check = verifyWith(idpJson(samlConfig("postBindingAuthnRequest", null)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("postBindingAuthnRequest");
    }

    @Test
    void unhealthyWhenEntityIdHoldsTheCustomersEntityIdInsteadOfAxonias() {

        // given - the exact swap that shipped: Keycloak introduced itself to Entra using Entra's own identifier,
        // which Entra rejects with AADSTS700016
        var check = verifyWith(idpJson(samlConfig("entityId", "https://sts.windows.net/tenant/")), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("entityId").contains(BASE_URL + "/realms/" + REALM);
    }

    @Test
    void unhealthyWhenTheIdpEntityIdIsMissing() {

        // given - nothing would then validate the Issuer on an incoming assertion
        var check = verifyWith(idpJson(samlConfig("idpEntityId", null)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("idpEntityId");
    }

    @Test
    void unhealthyWhenTheNameIdPolicyFormatIsMissing() {

        // given - unset, the username becomes a persistent NameID blob rather than the member's address
        var check = verifyWith(idpJson(samlConfig("nameIDPolicyFormat", null)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("nameIDPolicyFormat");
    }

    @Test
    void unhealthyWhenTheSigningCertificateIsMissing() {

        // when
        var check = verifyWith(idpJson(samlConfig("signingCertificate", null)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("signingCertificate");
    }

    /**
     * A connection Keycloak fetches its own certificates for carries none on the row, and is not missing anything.
     * Demanding the static value from it as well would report every descriptor-URL connection unhealthy forever, which
     * is a check disagreeing with what provisioning writes - the exact failure this class exists to prevent.
     */
    @Test
    void healthyWhenKeycloakFetchesItsOwnCertificatesFromTheDescriptorUrl() {

        // when
        var check = verifyWith(idpJson(samlConfig(descriptorUrlInsteadOfACertificate())), ORG_WITH_REAL_DOMAIN);

        // then
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();
    }

    /**
     * The other half of the same rule, and the reason it is stated as a condition rather than dropped: a connection
     * that is not fetching its own certificates still has to carry one.
     */
    @Test
    void unhealthyWhenAConnectionNotUsingTheDescriptorUrlHasNoCertificate() {

        // given - the key is present but off, which is a paste-path connection like any other
        var overrides = new LinkedHashMap<String, String>();
        overrides.put("signingCertificate", null);
        overrides.put("useMetadataDescriptorUrl", "false");

        // when
        var check = verifyWith(idpJson(samlConfig(overrides)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("signingCertificate");
    }

    /**
     * A provider claiming to fetch its own certificates from nowhere has nothing to validate an assertion against, so
     * the descriptor arm asserts the address is there rather than only that the certificate may be absent.
     */
    @Test
    void unhealthyWhenTheDescriptorUrlIsSwitchedOnButAbsent() {

        // given
        var overrides = new LinkedHashMap<String, String>();
        overrides.put("signingCertificate", null);
        overrides.put("useMetadataDescriptorUrl", "true");

        // when
        var check = verifyWith(idpJson(samlConfig(overrides)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("metadataDescriptorUrl");
    }

    private static Map<String, String> descriptorUrlInsteadOfACertificate() {

        var overrides = new LinkedHashMap<String, String>();
        overrides.put("signingCertificate", null);
        overrides.put("metadataDescriptorUrl", DESCRIPTOR_URL);
        overrides.put("useMetadataDescriptorUrl", "true");
        return overrides;
    }

    // -------------------------------------------------------------------------
    // Trust root agreement
    //
    // A trust-root violation is found inside providerConfig, which wins over organizationDomains, so the two unhealthy
    // cases below never read the organizations listing and must not stub it.
    // -------------------------------------------------------------------------

    /**
     * The row's trust root is a claim about Keycloak's state that nothing else can see, and it decides whether a SAML
     * sign-in may prove a Microsoft directory. Verify is the one place that reads both sides.
     */
    @Test
    void unhealthyWhenTheRowSaysDescriptorUrlButKeycloakHoldsAPastedCertificate() {

        var check = verifyWith(checkSpecOn(SamlTrustRoot.DESCRIPTOR_URL, DESCRIPTOR_URL), idpJson(samlConfig()), null);

        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("DESCRIPTOR_URL").contains("signingCertificate");
    }

    @Test
    void unhealthyWhenTheRowSaysPastedCertificateButKeycloakFetchesItsOwn() {

        var check = verifyWith(checkSpecOn(SamlTrustRoot.PASTED_CERTIFICATE, null),
                idpJson(samlConfig(descriptorUrlInsteadOfACertificate())), null);

        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("PASTED_CERTIFICATE").contains("useMetadataDescriptorUrl");
    }

    /**
     * The flag agreeing is not the whole claim, and this is the state that satisfies it while defeating its point: a
     * Keycloak downloading certificates diligently from somebody else's address validates against whoever publishes
     * that document, which is exactly what the descriptor root is supposed to rule out. Both addresses are named,
     * because an administrator cannot act on a mismatch they cannot see either side of.
     */
    @Test
    void unhealthyWhenTheDescriptorFlagAgreesAndTheAddressDoesNot() {

        var check = verifyWith(checkSpecOn(SamlTrustRoot.DESCRIPTOR_URL, "https://idp.acme/federationmetadata.xml"),
                idpJson(samlConfig(descriptorUrlInsteadOfACertificate())), null);

        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("https://idp.acme/federationmetadata.xml").contains(DESCRIPTOR_URL);
    }

    @Test
    void healthyWhenTheRecordedTrustRootMatchesWhatKeycloakHolds() {

        assertThat(verifyWith(checkSpecOn(SamlTrustRoot.PASTED_CERTIFICATE, null), idpJson(samlConfig()),
                withSuccess(ORG_WITH_REAL_DOMAIN, MediaType.APPLICATION_JSON)).healthy()).isTrue();
        assertThat(verifyWith(checkSpecOn(SamlTrustRoot.DESCRIPTOR_URL, DESCRIPTOR_URL),
                idpJson(samlConfig(descriptorUrlInsteadOfACertificate())),
                withSuccess(ORG_WITH_REAL_DOMAIN, MediaType.APPLICATION_JSON)).healthy()).isTrue();
    }

    /** A row written before the column existed claims nothing, so nothing is asserted against it. */
    @Test
    void anUnrecordedTrustRootAssertsNothing() {

        assertThat(verifyWith(checkSpecOn(null, null), idpJson(samlConfig(descriptorUrlInsteadOfACertificate())),
                withSuccess(ORG_WITH_REAL_DOMAIN, MediaType.APPLICATION_JSON)).healthy()).isTrue();
    }

    private static ConnectionCheckSpec checkSpecOn(SamlTrustRoot root, String samlMetadataUrl) {

        return ConnectionCheckSpec.builder().organizationId("default").baseAlias(ALIAS)
                .routes(List.of(new BrokerRoute("acme.example", ALIAS))).protocol(SsoProtocol.SAML)
                .provider(IdpProvider.GENERIC_SAML).samlTrustRoot(root).samlMetadataUrl(samlMetadataUrl).build();
    }

    @Test
    void unhealthyWhenTheProviderIsGoneFromTheRealmEntirely() {

        // when
        var check = verifyWith(null, null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("not present in the realm");
    }

    /**
     * Keycloak refusing the service-account token on the provider read says nothing about the connection: read as
     * absence it became a persisted "not present in the realm" verdict. It fails the check the way a Keycloak outage
     * does, and the interceptor drops the refused token, so the next check mints a fresh one.
     */
    @Test
    void aRefusedProviderReadFailsTheCheckAndTheNextCheckMintsAFreshToken() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var props = new KeycloakGroupsProperties(BASE_URL, REALM, "admin-cli", "secret");
        var adapter = new KeycloakIdentityBrokerAdapter(KeycloakAdminClients.on(builder, props), props);
        expectToken(server);
        expectMapperAndProviderReads(server, IDP_URL, withStatus(HttpStatus.UNAUTHORIZED));
        expectToken(server);
        expectRouteHealthy(server, ALIAS);

        // when
        var refused = catchThrowable(() -> adapter.verifyConnection(singleRouteCheckSpec()));
        var retried = adapter.verifyConnection(singleRouteCheckSpec());

        // then
        server.verify();
        assertThat(refused).isInstanceOf(HttpClientErrorException.Unauthorized.class);
        assertThat(retried.healthy()).as(String.valueOf(retried.detail())).isTrue();
    }

    // -------------------------------------------------------------------------
    // Organization domains
    // -------------------------------------------------------------------------

    @Test
    void unhealthyWhenTheOrganizationStillCarriesTheProvisioningPlaceholderDomain() {

        // given - the synthetic <slug>.hub.invalid domain enterprise provisioning seeds. It is called out by name
        // rather than folded into a generic missing-domain message, because it points at a specific broken step.
        var check = verifyWith(idpJson(samlConfig()), ORG_WITH_PLACEHOLDER_DOMAIN);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("placeholder").contains("acme.hub.invalid").contains("acme.example");
    }

    @Test
    void unhealthyWhenTheOrganizationDoesNotCarryTheConnectionsDomain() {

        // when
        var check = verifyWith(idpJson(samlConfig()), organizationWith(routed("other.example", ALIAS)));

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).isEqualTo(
                "acme.example: organization default does not carry email domain acme.example (has [other.example])");
    }

    /**
     * Without a binding the address matches the Organization but no provider is selected for it, and the member is told
     * their domain belongs to an organization they have no account in. The provider used to carry this binding as
     * {@code kc.org.domain}; Keycloak 26.8 reads it from the Organization's domain alone.
     */
    @Test
    void unhealthyWhenTheOrganizationRoutesTheDomainToNoProvider() {

        // when
        var check = verifyWith(idpJson(samlConfig()), organizationWith(unrouted("acme.example")));

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail())
                .isEqualTo("acme.example: organization default does not route acme.example to identity provider "
                        + ALIAS + " (routes it to no identity provider)");
    }

    @Test
    void unhealthyWhenTheOrganizationRoutesTheDomainToAnotherProvider() {

        // when
        var check = verifyWith(idpJson(samlConfig()), organizationWith(routed("acme.example", "acme-okta")));

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail())
                .isEqualTo("acme.example: organization default does not route acme.example to identity provider "
                        + ALIAS + " (routes it to acme-okta)");
    }

    /** A binding without the redirect names the provider and never sends anyone to it. */
    @Test
    void unhealthyWhenTheOrganizationBindsTheDomainWithoutRedirectingToIt() {

        // when
        var check = verifyWith(idpJson(samlConfig()), organizationWith(domain("acme.example", ALIAS, false)));

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail())
                .isEqualTo("acme.example: organization default does not route acme.example to identity provider "
                        + ALIAS + " (routes it to " + ALIAS + " without redirecting to it)");
    }

    @Test
    void unhealthyWhenTheOrganizationIsMissingFromTheRealm() {

        // when
        var check = verifyWith(idpJson(samlConfig()), "[]");

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("not present in the realm");
    }

    @Test
    void unhealthyWhenTheOrganizationListingComesBackWithNoBodyAtAll() {

        // given - an admin API that answers the organization search with 204 and no body. The domain assertion has
        // nothing to read, and the one thing it must not do is treat "I could not tell" as "domain is fine": that is
        // precisely the shape of green badge over broken routing this whole class exists to prevent.
        var check = verifyWith(singleRouteCheckSpec(), idpJson(samlConfig()), withStatus(HttpStatus.NO_CONTENT));

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("not present in the realm");
    }

    @Test
    void unhealthyWhenTheOrganizationCarriesNoDomainsKeyAtAll() {

        // given - a freshly created Organization that was never given any domain, rather than one holding the wrong
        // one. It must still be named as not carrying the connection's domain, not read as an empty-so-anything-goes.
        var check = verifyWith(idpJson(samlConfig()), "[{\"id\":\"org-1\",\"alias\":\"default\"}]");

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("does not carry email domain").contains("acme.example");
    }

    // -------------------------------------------------------------------------
    // A connection that routes on no email domain at all
    // -------------------------------------------------------------------------

    /**
     * A connection with no email domain does not do home-domain discovery, so no Organization domain may route to it.
     * The organization is read all the same: what it must not do is still send somebody there.
     */
    @Test
    void healthyWhenTheConnectionDeclaresNoEmailDomainAndNothingRoutesToIt() {

        // when
        var check = verifyWith(checkSpec(List.of()), idpJson(samlConfig()),
                withSuccess(organizationWith(routed("acme.example", "acme-okta"), unrouted("other.example")),
                        MediaType.APPLICATION_JSON));

        // then - still healthy, and the SAML assertions above it all still ran
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();
        assertThat(check.detail()).isNull();
    }

    /**
     * The binding a connection's last domain leaves behind when it loses verification. Left in place, the Organization
     * goes on signing people in through a provider that routes nobody by intent.
     */
    @Test
    void unhealthyWhenAnOrganizationDomainStillRoutesToAProviderServingNoDomain() {

        // when
        var check = verifyWith(checkSpec(List.of()), idpJson(samlConfig()),
                withSuccess(organizationWith(unrouted("other.example"), routed("acme.example", ALIAS)),
                        MediaType.APPLICATION_JSON));

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).isEqualTo("organization default still routes acme.example to identity provider "
                + ALIAS + ", which does not serve it");
    }

    @Test
    void stillAssertsSamlSecurityKeysForAConnectionWithNoEmailDomain() {

        // given - skipping the domain assertions must not become skipping everything: signature validation is still
        // mandatory for a connection that happens not to route by email domain
        var check = verifyWith(checkSpec(List.of()), idpJson(samlConfig("validateSignature", null)), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("validateSignature");
    }

    // -------------------------------------------------------------------------
    // Every route, not the first domain
    // -------------------------------------------------------------------------

    private static final String SECOND_ALIAS = "acme-saml--acme-co-uk";
    private static final String SECOND_DOMAIN = "acme.co.uk";
    private static final String SECOND_IDP_URL = ADMIN + "/identity-provider/instances/" + SECOND_ALIAS;
    private static final String ORG_WITH_BOTH_DOMAINS = organizationWith(routed("acme.example", ALIAS),
            routed(SECOND_DOMAIN, SECOND_ALIAS));

    private static String idpJsonFor(String alias, String config) {
        return idpJsonFor(alias, MANAGED_LINK, config);
    }

    /** The four reads every route's verification makes before it looks at the organization at all. */
    private static void expectMapperAndProviderReads(MockRestServiceServer server, String idpUrl,
            ResponseCreator idpResponse) {
        server.expect(requestTo(idpUrl + "/mappers")).andRespond(withSuccess(MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrl + "/mapper-types"))
                .andRespond(withSuccess(SUPPORTED_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess(PROFILE_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(idpUrl)).andRespond(idpResponse);
    }

    private static void expectRouteHealthy(MockRestServiceServer server, String alias) {
        expectMapperAndProviderReads(server, ADMIN + "/identity-provider/instances/" + alias,
                withSuccess(idpJsonFor(alias, samlConfig()), MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL))
                .andRespond(withSuccess(ORG_WITH_BOTH_DOMAINS, MediaType.APPLICATION_JSON));
    }

    private static ConnectionCheck verifyRoutesWith(MockRestServiceServer server, RestClient.Builder builder,
            ConnectionCheckSpec spec) {
        var props = new KeycloakGroupsProperties(BASE_URL, REALM, "admin-cli", "secret");
        var adapter = new KeycloakIdentityBrokerAdapter(KeycloakAdminClients.on(builder, props), props);
        var check = adapter.verifyConnection(spec);
        server.verify();
        return check;
    }

    /** The service-account token every verifyConnection call fetches before its first read. */
    private static void expectToken(MockRestServiceServer server) {
        server.expect(requestTo(TOKEN_ENDPOINT)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(TOKEN_JSON, MediaType.APPLICATION_JSON));
    }

    /**
     * The point of the whole item. A connection declaring two domains but routing one used to report healthy, because
     * verification asserted the first configured domain and agreed with the defect instead of detecting it. The
     * administrator's only clue was a member who could not sign in.
     */
    @Test
    void unhealthyWhenASecondDeclaredDomainIsNotRouted() {

        // given - the first route is perfect; the second domain's provider is not in the realm at all
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        expectToken(server);
        expectRouteHealthy(server, ALIAS);
        expectMapperAndProviderReads(server, SECOND_IDP_URL, withStatus(HttpStatus.NOT_FOUND));

        // when
        var check = verifyRoutesWith(server, builder, checkSpec(
                List.of(new BrokerRoute("acme.example", ALIAS), new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS))));

        // then - the detail names the domain, which is the only thing that tells an administrator what to fix
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains(SECOND_DOMAIN).contains("not present in the realm");
    }

    @Test
    void healthyOnlyWhenEveryRouteIs() {

        // given
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        expectToken(server);
        expectRouteHealthy(server, ALIAS);
        expectRouteHealthy(server, SECOND_ALIAS);

        // when
        var check = verifyRoutesWith(server, builder, checkSpec(
                List.of(new BrokerRoute("acme.example", ALIAS), new BrokerRoute(SECOND_DOMAIN, SECOND_ALIAS))));

        // then
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();
        assertThat(check.detail()).isNull();
    }

    /**
     * A connection with no routable domain is still verified, on its base alias, and its detail names no domain because
     * it has none. Skipping it outright would report a connection whose credentials or SAML signature validation are
     * broken as healthy, and defer the discovery to whenever one of its domains is verified.
     */
    @Test
    void verifiesTheBaseAliasWithNoDomainToNameWhenTheConnectionRoutesNone() {

        // given - signature validation is off, which stays mandatory for a connection that routes no domain
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        expectToken(server);
        expectMapperAndProviderReads(server, IDP_URL,
                withSuccess(idpJsonFor(ALIAS, samlConfig("validateSignature", null)), MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL))
                .andRespond(withSuccess(organizationWith(unrouted("acme.example")), MediaType.APPLICATION_JSON));

        // when
        var check = verifyRoutesWith(server, builder, checkSpec(List.of()));

        // then - the detail is the violation itself, with no domain prefixed in front of it
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).startsWith("identity provider " + ALIAS).contains("validateSignature");
    }

    // -------------------------------------------------------------------------
    // OIDC provider configuration
    // -------------------------------------------------------------------------

    private static final String OIDC_ALIAS = "acme-oidc";
    private static final String OIDC_IDP_URL = ADMIN + "/identity-provider/instances/" + OIDC_ALIAS;
    private static final String ORG_ROUTING_TO_OIDC = organizationWith(routed("acme.example", OIDC_ALIAS));
    private static final String OIDC_TYPES_JSON = "{\"oidc-user-attribute-idp-mapper\":{}}";
    private static final String OIDC_PROFILE_JSON = """
            {"attributes":[{"name":"email"},{"name":"displayName"},{"name":"picture"},
             {"name":"groups","multivalued":true}]}""";
    private static final String OIDC_MAPPERS_JSON = """
            [
             {"id":"m1","name":"email-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"INHERIT","user.attribute":"email","claim":"email"}},
             {"id":"m2","name":"display-name-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"displayName","claim":"name"}},
             {"id":"m3","name":"groups-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"FORCE","user.attribute":"groups","claim":"groups"}},
             {"id":"m4","name":"picture-importer","identityProviderMapper":"oidc-user-attribute-idp-mapper",
              "config":{"syncMode":"INHERIT","user.attribute":"picture","claim":"picture"}}
            ]""";

    /** Keycloak's stored config for a correctly provisioned OIDC connection, taken apart one key at a time below. */
    private static String oidcConfig(Map<String, String> overrides) {

        var config = new LinkedHashMap<String, String>();
        config.put("issuer", "https://acme.okta.com");
        config.put("clientId", "cid");
        config.put("authorizationUrl", "https://acme.okta.com/authorize");
        config.put("tokenUrl", "https://acme.okta.com/token");
        config.put("jwksUrl", "https://acme.okta.com/keys");
        config.put("useJwksUrl", "true");
        config.put("validateSignature", "true");
        config.put("axonia.connection", OIDC_ALIAS);
        overrides.forEach((key, value) -> {
            if (value == null) {
                config.remove(key);
            } else {
                config.put(key, value);
            }
        });
        var entries = config.entrySet().stream().map(e -> "\"" + e.getKey() + "\":\"" + e.getValue() + "\"")
                .collect(Collectors.joining(","));
        return "{" + entries + "}";
    }

    private static String oidcConfig(String overrideKey, String overrideValue) {
        var overrides = new LinkedHashMap<String, String>();
        overrides.put(overrideKey, overrideValue);
        return oidcConfig(overrides);
    }

    private static ConnectionCheckSpec oidcCheckSpec() {
        return ConnectionCheckSpec.builder().organizationId("default").baseAlias(OIDC_ALIAS)
                .routes(List.of(new BrokerRoute("acme.example", OIDC_ALIAS))).protocol(SsoProtocol.OIDC)
                .provider(IdpProvider.GENERIC_OIDC).build();
    }

    /** A null {@code organizationsJson} answers the organization listing with {@link #ORG_ROUTING_TO_OIDC}. */
    private static ConnectionCheck verifyOidcWith(String config, String organizationsJson) {

        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        expectToken(server);
        server.expect(requestTo(OIDC_IDP_URL + "/mappers"))
                .andRespond(withSuccess(OIDC_MAPPERS_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(OIDC_IDP_URL + "/mapper-types"))
                .andRespond(withSuccess(OIDC_TYPES_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(PROFILE_URL)).andRespond(withSuccess(OIDC_PROFILE_JSON, MediaType.APPLICATION_JSON));
        server.expect(requestTo(OIDC_IDP_URL))
                .andRespond(withSuccess(idpJsonFor(OIDC_ALIAS, config), MediaType.APPLICATION_JSON));
        server.expect(requestTo(ORG_SEARCH_URL)).andRespond(withSuccess(
                organizationsJson == null ? ORG_ROUTING_TO_OIDC : organizationsJson, MediaType.APPLICATION_JSON));
        return verifyRoutesWith(server, builder, oidcCheckSpec());
    }

    @Test
    void oidcHealthyWhenEveryProvisionedKeyIsPresentAndCorrect() {

        // when
        var check = verifyOidcWith(oidcConfig(new LinkedHashMap<>()), ORG_ROUTING_TO_OIDC);

        // then
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();
        assertThat(check.detail()).isNull();
    }

    /**
     * The endpoints come from the customer's own discovery document, which is a stranger's JSON reached at an address
     * an administrator chose. {@code OidcBrokerEndpoints} refuses one off the public internet on the way in; this is
     * the same rule asked of what Keycloak is actually holding, which is the only question that can see a provider
     * edited in Keycloak's own console or one provisioned before that refusal existed.
     */
    @Test
    void unhealthyWhenTheTokenEndpointKeycloakHoldsIsOffThePublicInternet() {

        // given - Keycloak POSTs the code exchange from inside the private network, so this address is reachable
        var check = verifyOidcWith(oidcConfig("tokenUrl", "https://10.0.0.5:8080/token"), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("tokenUrl").contains("publicly reachable");
    }

    /**
     * Keycloak defaults an OIDC provider's signature validation to off, so a key set held beside a broker that never
     * checks a signature is an ID token accepted unverified.
     */
    @Test
    void unhealthyWhenAKeySetIsHeldWithoutSignatureValidation() {

        // when
        var check = verifyOidcWith(oidcConfig("validateSignature", null), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("validateSignature").contains("not set");
    }

    /**
     * The one shape that must stay healthy. A provider that did not answer at write time leaves every endpoint key
     * absent by design, and the connection is saved anyway so an outage at the customer's end does not cost an
     * administrator their work. Verification runs on that same write, so a presence assertion here would turn that
     * deliberate state into a refused save.
     */
    @Test
    void oidcHealthyWhenTheProviderPublishedNoEndpointsAtAll() {

        // given
        var undiscovered = new LinkedHashMap<String, String>();
        undiscovered.put("authorizationUrl", null);
        undiscovered.put("tokenUrl", null);
        undiscovered.put("jwksUrl", null);
        undiscovered.put("useJwksUrl", null);
        undiscovered.put("validateSignature", null);

        // when
        var check = verifyOidcWith(oidcConfig(undiscovered), ORG_ROUTING_TO_OIDC);

        // then
        assertThat(check.healthy()).as(String.valueOf(check.detail())).isTrue();
    }

    /** The issuer is written on every OIDC connection, discovery or no discovery, so its absence is a defect. */
    @Test
    void unhealthyWhenTheIssuerIsNotSet() {

        // when
        var check = verifyOidcWith(oidcConfig("issuer", null), null);

        // then
        assertThat(check.healthy()).isFalse();
        assertThat(check.detail()).contains("issuer").contains("not set");
    }
}
