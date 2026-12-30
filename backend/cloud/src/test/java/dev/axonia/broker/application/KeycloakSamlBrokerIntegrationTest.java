package dev.axonia.broker.application;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClientResponseException;
import org.testcontainers.containers.GenericContainer;

import dev.axonia.SharedKeycloak;
import dev.axonia.broker.adapter.out.keycloak.BrokerConfigAssertions;
import dev.axonia.broker.adapter.out.keycloak.KeycloakIdentityBrokerAdapter;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerConnectionSpec;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRoute;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheckSpec;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.identity.api.IdpProvider;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Proves the shipped SAML branch of {@link KeycloakIdentityBrokerAdapter} against a real Keycloak, which the OIDC-only
 * {@code SsoBrokerIntegrationTest} never exercised.
 *
 * <p>
 * The risk this retires is specific: Keycloak answers 201 for an identity-provider mapper type it does not recognise
 * and then never runs it. A SAML connection provisioned with a wrong type string would look provisioned, link to the
 * organization, and map no attributes at all. Creating the provider therefore proves nothing on its own; what matters
 * is that Keycloak persisted {@code saml-user-attribute-idp-mapper} under a name it actually supports, keyed on
 * {@code attribute.name}.
 *
 * <p>
 * Follows the container and wiring pattern of {@code SsoBrokerIntegrationTest} and {@code HubKeycloakIntegrationTest},
 * and reuses the metadata fixture from {@link SamlMetadataParserTest} rather than inventing a second one.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("DEV")
@Tag("integration")
class KeycloakSamlBrokerIntegrationTest {

    private static final String REALM = "axonia-dev";
    private static final String ORGANIZATION = "acme-saml";
    private static final String ALIAS = "acme-test-saml";
    private static final String SAML_ATTRIBUTE_MAPPER = "saml-user-attribute-idp-mapper";
    private static final String ENTRA_ORGANIZATION = "acme-entra";
    private static final String ENTRA_ALIAS = "acme-test-entra";
    private static final String ENTRA_DOMAIN = "acme-entra.example";
    private static final String DESCRIPTOR_ORGANIZATION = "acme-descriptor";
    private static final String DESCRIPTOR_ALIAS = "acme-test-descriptor";
    private static final String DESCRIPTOR_DOMAIN = "acme-descriptor.example";
    private static final String DESCRIPTOR_URL = "https://idp.acme-descriptor.example/federationmetadata.xml";
    /**
     * The switched-on-with-no-URL case gets its own alias and domain rather than sharing {@link #DESCRIPTOR_ALIAS}.
     * Shared, whichever test ran second sent a PUT over the provider the first had already created, and under one
     * surefire order that turned the create test into an update - which would stop it proving that Keycloak
     * <strong>accepts a fresh create</strong> carrying both descriptor keys and no {@code signingCertificate}. That is
     * ADR-0040's one load-bearing measurement, and this repo runs both orders.
     */
    private static final String SWITCH_ORGANIZATION = "acme-switch";
    private static final String SWITCH_ALIAS = "acme-test-descriptor-switch";
    private static final String SWITCH_DOMAIN = "acme-switch.example";

    static final GenericContainer<?> KEYCLOAK = SharedKeycloak.container();

    @Autowired
    private IdentityBrokerAdmin brokerAdmin;

    @Autowired
    private JsonMapper jsonMapper;

    private final HttpClient http = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void keycloakProperties(DynamicPropertyRegistry registry) {
        registry.add("axonia.idp.keycloak.base-url",
                () -> "http://%s:%d".formatted(KEYCLOAK.getHost(), KEYCLOAK.getMappedPort(8080)));
        registry.add("axonia.idp.keycloak.realm", () -> REALM);
        // Service account credentials match axonia-dev-realm.json (client axonia-svc, secret s3cr3t)
        registry.add("axonia.idp.keycloak.client-id", () -> "axonia-svc");
        registry.add("axonia.idp.keycloak.client-secret", () -> "s3cr3t");
        // JwtDecoder bean is required even though no JWT is decoded in this test.
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> "http://%s:%d/realms/%s".formatted(KEYCLOAK.getHost(), KEYCLOAK.getMappedPort(8080), REALM));
    }

    @Test
    void upsertConnection_provisionsASamlIdentityProvider() throws Exception {

        // when
        brokerAdmin.upsertConnection(samlSpec());

        // then
        var actual = jsonMapper.readTree(adminGet("/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS));
        assertThat(actual.get("providerId").asString()).isEqualTo("saml");
        assertThat(actual.get("alias").asString()).isEqualTo(ALIAS);
        assertThat(actual.get("enabled").asBoolean()).isTrue();
    }

    /**
     * Since Keycloak 26.8 a provider no longer carries the Organization it belongs to or the domain it serves: the link
     * is one of the provider's {@code organizationLinks}, and the route is the Organization's domain naming the
     * provider. Both are read back from where Keycloak keeps them rather than from what provisioning sent.
     */
    @Test
    void upsertConnection_linksTheSamlProviderAsManagedAndRoutesItsDomainToIt() throws Exception {

        // when
        brokerAdmin.upsertConnection(samlSpec());

        // then
        var organizationKcId = jsonMapper
                .readTree(adminGet("/admin/realms/" + REALM + "/organizations?q=alias:" + ORGANIZATION)).get(0)
                .get("id").asString();
        var organization = jsonMapper
                .readTree(adminGet("/admin/realms/" + REALM + "/organizations/" + organizationKcId));
        var domain = organization.path("domains").valueStream()
                .filter(d -> "acme-saml.example".equals(d.path("name").asString(""))).findFirst().orElseThrow();
        assertThat(domain.path("identityProviderAlias").asString("")).isEqualTo(ALIAS);
        assertThat(domain.path("autoRedirect").asBoolean(false)).isTrue();

        // and
        var link = jsonMapper.readTree(adminGet("/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS))
                .path("organizationLinks").valueStream()
                .filter(l -> organizationKcId.equals(l.path("organizationId").asString(""))).findFirst().orElseThrow();
        assertThat(link.path("membershipType").asString("")).isEqualTo("MANAGED");
        assertThat(link.path("autoMembership").asBoolean(false)).isTrue();
    }

    @Test
    void upsertConnection_persistsSamlAttributeMappersKeycloakActuallySupports() throws Exception {

        // given
        brokerAdmin.upsertConnection(samlSpec());

        // when
        var actual = jsonMapper
                .readTree(adminGet("/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS + "/mappers"));
        var supported = jsonMapper.readTree(
                adminGet("/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS + "/mapper-types"));

        // then - email, display name and groups; no picture mapper on the SAML branch
        assertThat(actual.size()).isEqualTo(3);
        // Discriminating control: an unfiltered global mapper-type registry would make every supported.has below
        // trivially true, degenerating the support check into a no-op.
        assertThat(supported.has("oidc-user-attribute-idp-mapper"))
                .as("/mapper-types must be filtered to the SAML provider, otherwise the support check proves nothing")
                .isFalse();
        for (var mapper : actual) {
            var name = mapper.get("name").asString();
            var type = mapper.get("identityProviderMapper").asString();
            // This equality is the assertion that constrains production: production only ever asks "is this type
            // supported", never "is it this exact string", so pinning the literal here is the only thing that would
            // catch a changed or mistyped SAML mapper name. Do not delete it in favour of the supported.has check.
            assertThat(type).as("mapper %s must use the SAML attribute mapper", name).isEqualTo(SAML_ATTRIBUTE_MAPPER);
            // supported.has cannot fail on the committed path - upsertConnection above runs this same support check
            // and would have thrown in the given block. Kept because it is load-bearing under mutation of the literal.
            assertThat(supported.has(type))
                    .as("mapper %s has type %s, which Keycloak does not support on a SAML connection", name, type)
                    .isTrue();
            assertThat(mapper.get("config").has("attribute.name"))
                    .as("mapper %s must read the assertion attribute via the attribute.name config key", name).isTrue();
        }
    }

    /**
     * Asserting a freshly provisioned connection is healthy would be tautological: {@code upsertConnection} runs the
     * identical verification and throws unless it passes. Deleting a mapper out of band is the state verification is
     * actually for, and is the only shape of this test that can fail independently.
     */
    @Test
    void verifyConnection_reportsAMapperDeletedOutOfBandAsUnhealthy() throws Exception {

        // given
        brokerAdmin.upsertConnection(samlSpec());
        adminDelete("/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS + "/mappers/"
                + mapperId("groups-importer"));

        // when
        var actual = brokerAdmin.verifyConnection(samlCheckSpec());

        // then
        assertThat(actual.healthy()).isFalse();
        assertThat(actual.detail()).contains("groups-importer");
    }

    /**
     * The Entra branch imports Entra's default claim URIs into Keycloak's native {@code firstName} / {@code lastName}
     * rather than into {@code displayName}. That only works if the realm's declarative user profile declares those two
     * attributes; without the declaration Keycloak discards the import silently and verification refuses the
     * connection. This is the end-to-end proof of the declaration against a real realm import.
     *
     * <p>
     * The fifth name is as load-bearing as the four: the {@code entra_tid} importer is what carries Entra's
     * {@code tenantid} assertion attribute into the user attribute the realm's client protocol mapper already emits,
     * and {@link EntraTenantProof} decides on the row's trust root whether that value proves anything. This assertion
     * is what would notice the importer going missing again.
     */
    @Test
    void upsertConnection_acceptsAnEntraSamlConnectionWhoseMappersImportTheNativeNameFields() throws Exception {

        // when - upsert runs verification itself and throws unless every imported attribute is declared
        brokerAdmin.upsertConnection(entraSamlSpec());

        // then
        assertThat(brokerAdmin.verifyConnection(entraCheckSpec()).healthy()).isTrue();
        var mappers = jsonMapper.readTree(
                adminGet("/admin/realms/" + REALM + "/identity-provider/instances/" + ENTRA_ALIAS + "/mappers"));
        var imported = new HashSet<String>();
        for (var mapper : mappers) {
            imported.add(mapper.get("config").get("user.attribute").asString());
        }
        assertThat(imported).containsExactlyInAnyOrder("email", "firstName", "lastName", "groups", "entra_tid");
    }

    /**
     * The whole descriptor-URL slice rests on two Keycloak key spellings, and nothing else in the suite can catch a
     * typo in either: every unit assertion restates the same literal from the same side of the boundary. This is the
     * one place the names are checked against a real Keycloak, by provisioning a SAML provider that carries them and
     * <strong>no</strong> {@code signingCertificate} at all and reading back what Keycloak actually persisted.
     *
     * <p>
     * The configuration comes from {@link SsoProviderConfigMapper#toBrokerConfig} rather than from literals written
     * here, so what is provisioned is the spelling production actually emits. Hand-writing the keys would have left a
     * typo introduced in the mapper invisible to this test.
     *
     * <p>
     * The upsert itself is half the proof: it runs {@link BrokerConfigAssertions} against the stored configuration and
     * throws unless the connection verifies, so a Keycloak that had silently dropped either key would fail here rather
     * than reporting a healthy connection with nothing to validate an assertion against.
     */
    @Test
    void upsertConnection_acceptsADescriptorUrlWithNoStaticCertificateAndKeepsBothKeys() throws Exception {

        // when
        brokerAdmin.upsertConnection(descriptorUrlSpec());

        // then
        var stored = jsonMapper
                .readTree(adminGet("/admin/realms/" + REALM + "/identity-provider/instances/" + DESCRIPTOR_ALIAS));
        var config = stored.get("config");
        assertThat(config.get("metadataDescriptorUrl").asString()).isEqualTo(DESCRIPTOR_URL);
        assertThat(config.get("useMetadataDescriptorUrl").asString()).isEqualTo("true");
        // The point of the shape: Keycloak keeps the certificates current from the URL, so the row holds none.
        assertThat(config.has("signingCertificate")).isFalse();
    }

    /**
     * Proves Keycloak reads {@code useMetadataDescriptorUrl} under that exact name, which reading a stored value back
     * cannot: a misspelt switch is simply persisted as an unknown key and returned unchanged, leaving a provider with
     * no validating keys at all. A Keycloak that understands the switch refuses it turned on with no address behind it,
     * and that refusal is the assertion.
     */
    @Test
    void upsertConnection_isRefusedWhenTheDescriptorSwitchIsOnWithNoUrlBehindIt() {

        assertThatThrownBy(() -> brokerAdmin.upsertConnection(switchedOnWithNoUrlSpec()))
                .isInstanceOf(RestClientResponseException.class)
                .hasMessageContaining("useMetadataDescriptorUrl needs a non-empty URL for metadataDescriptorUrl");
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    /**
     * Builds the SAML provider config exactly as {@code SsoConnectionService} does: parse the customer's metadata
     * document, then hand the adapter the flat key/value map Keycloak expects.
     */
    private BrokerConnectionSpec samlSpec() {
        var metadata = new SamlMetadataParser().parse(SamlMetadataParserTest.XML);
        // Note there is no "entityId" here: that key is axonia's own SP entity id and the adapter derives it from
        // the deployment's Keycloak base URL. The customer's entity id travels as "idpEntityId".
        // ownedAliases names the alias: it is reused across several test methods against the same shared Keycloak
        // container, so a later method's call legitimately re-upserts what an earlier method already provisioned.
        return BrokerConnectionSpec.builder().organizationId(ORGANIZATION).baseAlias(ALIAS)
                .routes(List.of(new BrokerRoute("acme-saml.example", ALIAS))).protocol(SsoProtocol.SAML)
                .displayName("Acme Test SAML").organizationDomains(List.of("acme-saml.example"))
                .provider(IdpProvider.GENERIC_SAML)
                .providerConfig(Map.of("idpEntityId", metadata.entityId(), "singleSignOnServiceUrl", metadata.ssoUrl(),
                        "signingCertificate", String.join(",", metadata.signingCertificates()), "postBindingResponse",
                        "true", "postBindingAuthnRequest", "true", "validateSignature", "true", "wantAssertionsSigned",
                        "true", "principalType", "SUBJECT", "nameIDPolicyFormat",
                        "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress"))
                .ownedAliases(List.of(ALIAS)).build();
    }

    /**
     * The same SAML connection, provisioned the way a descriptor-URL connection is, with the configuration built by
     * {@link SsoProviderConfigMapper} exactly as a real write builds it. The URL is deliberately one nothing serves:
     * what is under test is whether Keycloak stores the keys production emits, not whether it can reach an identity
     * provider that does not exist.
     */
    private BrokerConnectionSpec descriptorUrlSpec() {
        var resolved = new SsoProviderConfig(null, SamlMetadataParserTest.XML, DESCRIPTOR_URL, null);
        return descriptorSpecWith(new SsoProviderConfigMapper().toBrokerConfig(SsoProtocol.SAML, resolved, null));
    }

    /**
     * The switch on, with nothing for it to point at. Keycloak's own {@code SAMLIdentityProviderConfig.validate}
     * refuses this, and that refusal is the only evidence available anywhere that Keycloak is reading the switch under
     * the name axonia spells it.
     *
     * <p>
     * Reading a key back proves nothing for this half of the pair: Keycloak persists an unrecognised config key
     * verbatim into a free-form map, so a misspelt {@code useMetadataDescriptorUrl} would be stored and read back
     * unchanged while the provider was left with no validating keys at all - the exact failure this slice exists to
     * prevent. Only a Keycloak that actually understands the switch can object to it being on and empty.
     */
    private BrokerConnectionSpec switchedOnWithNoUrlSpec() {
        var config = new LinkedHashMap<>(descriptorUrlSpec().providerConfig());
        config.remove("metadataDescriptorUrl");
        return BrokerConnectionSpec.builder().organizationId(SWITCH_ORGANIZATION).baseAlias(SWITCH_ALIAS)
                .routes(List.of(new BrokerRoute(SWITCH_DOMAIN, SWITCH_ALIAS))).protocol(SsoProtocol.SAML)
                .displayName("Acme Test Descriptor Switch").organizationDomains(List.of(SWITCH_DOMAIN))
                .provider(IdpProvider.GENERIC_SAML).providerConfig(config).ownedAliases(List.of(SWITCH_ALIAS)).build();
    }

    private BrokerConnectionSpec descriptorSpecWith(Map<String, String> providerConfig) {
        return BrokerConnectionSpec.builder().organizationId(DESCRIPTOR_ORGANIZATION).baseAlias(DESCRIPTOR_ALIAS)
                .routes(List.of(new BrokerRoute(DESCRIPTOR_DOMAIN, DESCRIPTOR_ALIAS))).protocol(SsoProtocol.SAML)
                .displayName("Acme Test Descriptor").organizationDomains(List.of(DESCRIPTOR_DOMAIN))
                .provider(IdpProvider.GENERIC_SAML).providerConfig(providerConfig)
                .ownedAliases(List.of(DESCRIPTOR_ALIAS)).build();
    }

    /** The same SAML provider config, provisioned as an Entra connection so the Entra mapper set is used. */
    private BrokerConnectionSpec entraSamlSpec() {
        var base = samlSpec();
        return BrokerConnectionSpec.builder().organizationId(ENTRA_ORGANIZATION).baseAlias(ENTRA_ALIAS)
                .routes(List.of(new BrokerRoute(ENTRA_DOMAIN, ENTRA_ALIAS))).protocol(SsoProtocol.SAML)
                .displayName("Acme Test Entra").organizationDomains(List.of(ENTRA_DOMAIN)).provider(IdpProvider.ENTRA)
                .providerConfig(base.providerConfig()).ownedAliases(List.of(ENTRA_ALIAS)).build();
    }

    private ConnectionCheckSpec entraCheckSpec() {
        return ConnectionCheckSpec.builder().organizationId(ENTRA_ORGANIZATION).baseAlias(ENTRA_ALIAS)
                .routes(List.of(new BrokerRoute(ENTRA_DOMAIN, ENTRA_ALIAS))).protocol(SsoProtocol.SAML)
                .provider(IdpProvider.ENTRA).build();
    }

    private ConnectionCheckSpec samlCheckSpec() {
        return ConnectionCheckSpec.builder().organizationId(ORGANIZATION).baseAlias(ALIAS)
                .routes(List.of(new BrokerRoute("acme-saml.example", ALIAS))).protocol(SsoProtocol.SAML)
                .provider(IdpProvider.GENERIC_SAML).build();
    }

    /** Obtains a short-lived master-realm admin token via password grant on admin-cli. */
    private String adminToken() throws Exception {
        var form = "grant_type=password&client_id=admin-cli&username=admin&password=admin";
        var response = http
                .send(HttpRequest.newBuilder(URI.create(kcBase() + "/realms/master/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("admin token endpoint: %s", response.body()).isEqualTo(200);
        return jsonMapper.readTree(response.body()).get("access_token").asString();
    }

    /** GET an Admin-API resource and return the response body as a string. */
    private String adminGet(String path) throws Exception {
        var response = http.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + adminToken()).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s: %s", path, response.body()).isEqualTo(200);
        return response.body();
    }

    /** DELETE an Admin-API resource, used to simulate out-of-band drift on a provisioned connection. */
    private void adminDelete(String path) throws Exception {
        var response = http.send(HttpRequest.newBuilder(URI.create(kcBase() + path))
                .header("Authorization", "Bearer " + adminToken()).DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("DELETE %s: %s", path, response.body()).isEqualTo(204);
    }

    /** Resolves the Keycloak id of a provisioned mapper by its provisioning name. */
    private String mapperId(String name) throws Exception {
        var mappers = jsonMapper
                .readTree(adminGet("/admin/realms/" + REALM + "/identity-provider/instances/" + ALIAS + "/mappers"));
        for (var mapper : mappers) {
            if (name.equals(mapper.get("name").asString())) {
                return mapper.get("id").asString();
            }
        }
        throw new AssertionError("no mapper named " + name + " on " + ALIAS);
    }

    private static String kcBase() {
        return "http://%s:%d".formatted(KEYCLOAK.getHost(), KEYCLOAK.getMappedPort(8080));
    }
}
