package dev.axonia.broker.adapter.in.web;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.htmlunit.WebClient;
import org.htmlunit.html.HtmlElement;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlInput;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;

import dev.axonia.SharedKeycloak;
import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.broker.application.CreateSsoConnectionRequest;
import dev.axonia.broker.application.EmailDomainClaims;
import dev.axonia.broker.application.EmailDomainRelease;
import dev.axonia.broker.application.SsoConnectionService;
import dev.axonia.broker.application.UpdateConnectionDetailsRequest;
import dev.axonia.broker.application.UpdateSsoConnectionRequest;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.domain.SsoConnectionHealth;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * What a member actually experiences when they type their address, for every domain their connection declares.
 *
 * <p>
 * Roadmap 0035 existed because a connection declaring two domains bound only the first: before Keycloak 26.8 a
 * provider's {@code kc.org.domain} held exactly one name, so the second domain's members fell through to a password
 * prompt for an account that has no password. Since 26.8 the binding lives on each of the Organization's domains
 * instead, through its {@code identityProviderAlias} and {@code autoRedirect}, and the same failure is a domain left
 * without either. Nothing caught it, and the reason nothing caught it is the point of this class. Every internal check
 * agreed with itself - verification asserted the same single domain provisioning had written - so the connection
 * reported healthy while covering a fraction of the people it claimed. The only evidence that could have exposed that
 * is a real browser typing a real address at a real Keycloak, which is what these drives are.
 *
 * <p>
 * Both drives go through {@link SsoConnectionService}, never straight to {@link IdentityBrokerAdmin}. The second drive
 * would otherwise prove nothing: the Organization domain union that stops one connection unrouting another is derived
 * in {@code ConnectionRouting}, above the port, so a test that handed the port a spec would be supplying the very
 * answer under test.
 *
 * <p>
 * SAML rather than OIDC, which is not a preference: {@code SsoProviderConfigMapper.validateIssuer} requires an
 * {@code https} issuer on a publicly reachable host, and the container answers on {@code http://localhost}. The routing
 * mechanism is identical either way - the binding is configuration on the Organization's domain, not on the protocol -
 * and the SAML branch reaches it without weakening a production validation for a test's convenience.
 *
 * <p>
 * The upstream identity provider is deliberately fictional. Keycloak's SAML broker uses the POST binding, so a routed
 * member is handed a self-submitting form whose action is the customer's SSO URL; with JavaScript off that form is read
 * rather than followed. That makes the assertion exact - the action names <em>which</em> connection took the sign-in -
 * and it means the drives need no upstream realm, no upstream users, and no redirect-URI fixtures.
 */
@SpringBootTest
@ActiveProfiles("DEV")
@Tag("integration")
@Sql(scripts = {"/sql/cloud-cleanup.sql", "/sql/cleanup.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
public class MultiDomainRoutingIntegrationTest {

    private static final String REALM = "axonia-dev";
    private static final String SPA_CLIENT = "axonia-frontend";
    private static final String APP_REDIRECT = "http://localhost:3000/auth/callback";

    private static final String IDP_ONE = "https://idp-one.example/saml/sso";
    private static final String IDP_TWO = "https://idp-two.example/saml/sso";

    private static final String NOT_ROUTED = "not routed";

    /**
     * Each test gets its own Organization and its own domains. Keycloak refuses one domain in two Organizations,
     * {@code sso_connection_domain} is {@code UNIQUE (domain)} across the whole table, and the realm outlives the
     * class, so a shared name would make the second test depend on the first having run.
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    static final GenericContainer<?> KEYCLOAK = SharedKeycloak.container();

    @Autowired
    private SsoConnectionService connections;

    @Autowired
    private EmailDomainClaims claims;

    @Autowired
    private EmailDomainRelease release;

    @Autowired
    private IdentityOrganizations identityOrganizations;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    @Qualifier("keycloakAdminRestClient")
    private RestClient keycloak;

    /** The caller. Nothing under test reads the JWT, and booting a servlet chain to mint one would prove nothing. */
    @MockitoBean
    private ClaimsReader claimsReader;

    @MockitoBean
    private AuthorizationGate gate;

    private final List<Created> created = new ArrayList<>();
    private final List<String> leftInTheRealm = new ArrayList<>();

    private String organizationId;
    private String first;
    private String second;
    private String unproved;

    @DynamicPropertySource
    static void keycloakProperties(DynamicPropertyRegistry registry) {
        registry.add("axonia.idp.keycloak.base-url", SharedKeycloak::baseUrl);
        registry.add("axonia.idp.keycloak.realm", () -> REALM);
        registry.add("axonia.idp.keycloak.client-id", () -> "axonia-svc");
        registry.add("axonia.idp.keycloak.client-secret", () -> "s3cr3t");
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> SharedKeycloak.issuer(REALM));
    }

    @BeforeEach
    void seedAnOrganizationThatHasProvedTwoDomains() {

        // No hyphen: SsoAliases derives its no-collision guarantee from hyphen-free Organization ids.
        var run = SEQUENCE.incrementAndGet();
        organizationId = "multidomain" + run;
        registerOrganization();
        first = "md" + run + "a.example";
        second = "md" + run + "b.example";
        unproved = "md" + run + "c.example";

        when(claimsReader.read()).thenReturn(IdentityClaims.builder().userId("admin-" + run)
                .organizationId(organizationId).displayName("Ada Min").email("ada@" + first).build());

        proveDomain(first);
        proveDomain(second);
        claimDomain(unproved);
    }

    /**
     * The defect this item was written for. A connection declaring two proved domains routes both of them, and the
     * third domain - declared but never proved - is the control that keeps the drive honest: without it, a drive that
     * answered "routed" to everything would read exactly the same.
     */
    @Test
    void everyProvedDomainOnOneConnectionReachesTheIdentityProvider() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of(first, second, unproved));

        assertThat(land("erin@" + first)).isEqualTo(IDP_ONE);
        assertThat(land("sam@" + second)).isEqualTo(IDP_ONE);
        assertThat(land("nobody@" + unproved)).isEqualTo(NOT_ROUTED);
    }

    /**
     * The defect the spike found on the way, which this item had not anticipated: reconciling the Organization's domain
     * list with one connection's domains dropped every domain that fell out of it, and with it that domain's route, so
     * adding a second connection silently unrouted the first - server-side, while axonia's own row still claimed to
     * cover the domain. Since Keycloak 26.8 the route sits on the domain itself, so the second connection's write must
     * also carry the first connection's binding across untouched rather than resending the domain without it.
     */
    @Test
    void aSecondConnectionOnTheSameOrganizationLeavesTheFirstRouting() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of(first));
        assertThat(land("erin@" + first)).isEqualTo(IDP_ONE);

        createConnection("Contoso SAML", IDP_TWO, List.of(second));

        assertThat(land("erin@" + first)).as("the first connection stopped routing when the second was added")
                .isEqualTo(IDP_ONE);
        assertThat(land("sam@" + second)).isEqualTo(IDP_TWO);
    }

    @Test
    void renamingTheCompanyLeavesItsLoginAsItIs() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of(first, second));
        var before = organizationAtKeycloak();

        identityOrganizations.renameHubOrganization(organizationId, "Southwind");

        var after = organizationAtKeycloak();
        assertThat(after.get("description").asString()).isEqualTo("Southwind");
        assertThat(after.get("domains")).isEqualTo(before.get("domains"));
        assertThat(after.get("attributes")).isEqualTo(before.get("attributes"));
        assertThat(land("erin@" + first)).isEqualTo(IDP_ONE);
        assertThat(land("sam@" + second)).isEqualTo(IDP_ONE);
    }

    private JsonNode organizationAtKeycloak() {

        var organizations = "/admin/realms/" + REALM + "/organizations";
        var id = keycloak.get().uri(organizations + "?q=alias:" + organizationId).retrieve().body(JsonNode.class).get(0)
                .get("id").asString();
        return keycloak.get().uri(organizations + "/" + id).retrieve().body(JsonNode.class);
    }

    /**
     * The gap the console shipped with: a connection created through the setup walk declares no domain, and nothing
     * could ever declare one afterwards, so no connection made in the product could ever route anybody.
     *
     * <p>
     * The drive is the only evidence worth having here, for the same reason the two above are. The declaration reaching
     * the row is provable from the row; that a member typing the address then lands on the customer's identity provider
     * is provable only by typing it. And the landing is what proves the second half at the same time: the SSO URL a
     * member is posted to is read from the provider's stored configuration, so a write that had replaced that
     * configuration - which is what any credential-carrying write would do here, having no credential to carry - would
     * land nowhere rather than on {@code IDP_ONE}.
     */
    @Test
    void declaringAProvedDomainStartsRoutingIt() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of());
        assertThat(land("erin@" + first)).as("a connection declaring nothing routed somebody").isEqualTo(NOT_ROUTED);

        renameAndDeclare("Acme Renamed", List.of(first));

        assertThat(land("erin@" + first)).isEqualTo(IDP_ONE);
    }

    /**
     * The other half of the same route, and the reason it is a declaration rather than a proof: taking the domain off
     * the connection has to stop it reaching the identity provider, or an administrator correcting a mistake could not.
     *
     * <p>
     * The Organization still carries the name afterwards: the reconciler deliberately never blanks a domain list, as
     * {@code ConnectionRouting.routableDomains} records, so the name stays with no provider bound to it. Up to Keycloak
     * 26.7 that state had an answer of its own, a notice that the domain matched an organization holding no account for
     * the address. 26.8 dropped the notice and answers with the password step, the same as an unrouted domain.
     */
    @Test
    void withdrawingADomainStopsItReachingTheIdentityProvider() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of(first));
        assertThat(land("erin@" + first)).isEqualTo(IDP_ONE);

        renameAndDeclare("Acme SAML", List.of());

        assertThat(land("erin@" + first)).isEqualTo(NOT_ROUTED);
    }

    @Test
    void aWithdrawnDomainIsRoutedByTheNextOrganizationThatProvesIt() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of(first, second));
        assertThat(land("erin@" + first)).isEqualTo(IDP_ONE);

        OrganizationScope.runAs(organizationId, () -> claims.revoke(organizationId, first));

        assertThat(land("erin@" + first)).isEqualTo(NOT_ROUTED);
        assertThat(land("sam@" + second)).isEqualTo(IDP_ONE);
        actAsAnotherOrganization();
        proveDomain(first);
        createConnection("Contoso SAML", IDP_TWO, List.of(first));
        assertThat(land("erin@" + first)).isEqualTo(IDP_TWO);
    }

    @Test
    void aWithdrawalKeycloakMissedIsSettledLater() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of(first, second));
        jdbc.update("DELETE FROM sso_email_domain_claim WHERE organization_id = ? AND domain = ?", organizationId,
                first);
        assertThat(land("erin@" + first)).isEqualTo(IDP_ONE);

        settle(first);

        assertThat(land("erin@" + first)).isEqualTo(NOT_ROUTED);
        assertThat(land("sam@" + second)).isEqualTo(IDP_ONE);
    }

    @Test
    void aRoutedDomainKeycloakLostIsBoundAgain() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of(first));
        var claimed = jdbc.update("UPDATE sso_email_domain_claim SET verified_at = NULL WHERE organization_id = ?",
                organizationId);
        settle(first);
        assertThat(claimed).isPositive();
        assertThat(land("erin@" + first)).isEqualTo(NOT_ROUTED);

        jdbc.update("UPDATE sso_email_domain_claim SET verified_at = now() WHERE organization_id = ?", organizationId);
        settle(first);

        assertThat(land("erin@" + first)).isEqualTo(IDP_ONE);
    }

    @Test
    void aConnectionThatIsNotCommittedLeavesNoProviderAndNoRoute() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of(second));
        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, "Undone SAML", List.of(first),
                IdpProvider.GENERIC_SAML, null, new SsoProviderConfig(null, metadataFor(IDP_TWO)));
        var alias = OrganizationScope.runAs(organizationId,
                () -> new TransactionTemplate(transactions).execute(undone -> {
                    undone.setRollbackOnly();
                    return connections.create(request).keycloakIdpAlias();
                }));
        assertThat(land("erin@" + first)).isEqualTo(IDP_TWO);
        assertThat(isDue()).isTrue();
        var unknown = unknownProviderWithAMember();

        OrganizationScope.runAs(organizationId, () -> release.settle(organizationId));

        assertThat(land("erin@" + first)).isEqualTo(NOT_ROUTED);
        assertThat(land("sam@" + second)).isEqualTo(IDP_ONE);
        assertThat(isDue()).isFalse();
        assertThatThrownBy(() -> keycloak.get().uri("/admin/realms/" + REALM + "/identity-provider/instances/" + alias)
                .retrieve().toBodilessEntity()).isInstanceOf(HttpClientErrorException.NotFound.class);
        assertThat(linksOf(unknown)).containsExactly(unknown.alias());
    }

    @Test
    void settlingADomainLeavesAProviderNobodyKnowsAndItsLinksInPlace() {

        createConnection("Acme SAML", IDP_ONE, List.of(first));
        var unknown = unknownProviderWithAMember();

        settle(first);

        assertThat(linksOf(unknown)).containsExactly(unknown.alias());
    }

    private record Unknown(String alias, String member) {
    }

    /** A copy of the connection's provider under a marker no connection has, and somebody who signs in through it. */
    private Unknown unknownProviderWithAMember() {

        var realm = "/admin/realms/" + REALM;
        var providers = realm + "/identity-provider/instances/";
        var alias = organizationId + "-unknown";
        var copy = (ObjectNode) keycloak.get().uri(providers + aliasOf(created.getLast())).retrieve()
                .body(JsonNode.class);
        copy.remove("internalId");
        copy.remove("organizationLinks");
        ((ObjectNode) copy.put("alias", alias).get("config")).put("axonia.connection", alias);
        post(realm + "/identity-provider/instances", copy);
        leftInTheRealm.add(providers + alias);
        var organization = keycloak.get().uri(realm + "/organizations?q=alias:" + organizationId).retrieve()
                .body(JsonNode.class).get(0).get("id").asString();
        post(realm + "/organizations/" + organization + "/identity-providers", "\"" + alias + "\"");
        var member = post(realm + "/users", Map.of("username", alias, "enabled", true));
        leftInTheRealm.add(realm + "/users/" + member);
        post(realm + "/users/" + member + "/federated-identity/" + alias, Map.of("userId", "erin", "userName", "erin"));
        return new Unknown(alias, member);
    }

    /** The id of what was made. */
    private String post(String path, Object body) {

        var made = keycloak.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body).retrieve()
                .toBodilessEntity().getHeaders().getLocation();
        return made == null ? null : made.getPath().substring(made.getPath().lastIndexOf('/') + 1);
    }

    private List<String> linksOf(Unknown unknown) {

        return keycloak.get().uri("/admin/realms/" + REALM + "/users/" + unknown.member() + "/federated-identity")
                .retrieve().body(JsonNode.class).valueStream().map(link -> link.get("identityProvider").asString())
                .toList();
    }

    private boolean isDue() {
        return OrganizationScope.runAs(organizationId, () -> release.isDue(organizationId));
    }

    private void settle(String domain) {

        jdbc.update("INSERT INTO email_domain_settlement (organization_id, domain, due_at) VALUES (?, ?, now())",
                organizationId, domain);
        OrganizationScope.runAs(organizationId, () -> release.settle(organizationId));
    }

    @Test
    void aWithdrawnDomainProvedAgainIsRoutedAgain() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of(first, second));
        OrganizationScope.runAs(organizationId, () -> claims.revoke(organizationId, second));
        assertThat(land("sam@" + second)).isEqualTo(NOT_ROUTED);

        proveDomain(second);
        renameAndDeclare("Acme SAML", List.of(first, second));

        assertThat(land("sam@" + second)).isEqualTo(IDP_ONE);
    }

    @Test
    void aDomainADeletedConnectionVouchedForIsRoutedByTheNextOrganizationThatProvesIt() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of());
        vouchFor(first, created.getLast().id());
        renameAndDeclare("Acme SAML", List.of(first));
        assertThat(land("erin@" + first)).isEqualTo(IDP_ONE);

        delete(created.removeLast());

        actAsAnotherOrganization();
        proveDomain(first);
        createConnection("Contoso SAML", IDP_TWO, List.of(first));
        assertThat(land("erin@" + first)).isEqualTo(IDP_TWO);
    }

    @Test
    void aDomainADirectoryVouchedForIsRoutedByItsOwnConnectionOnly() throws Exception {

        createConnection("Acme SAML", IDP_ONE, List.of());
        vouchFor(first, created.getLast().id());

        createConnection("Contoso SAML", IDP_TWO, List.of(first));

        assertThat(land("erin@" + first)).isEqualTo(NOT_ROUTED);
    }

    @Test
    void aConnectionWhoseImporterIsOutdatedIsReportedAndRepairedByTheNextSave() {

        createConnection("Acme SAML", IDP_ONE, List.of(first));
        var alias = aliasOf(created.getLast());
        outdate(alias, "email-importer");

        assertThat(verified()).isEqualTo(SsoConnectionHealth.UNHEALTHY);

        renameAndDeclare("Acme SAML", List.of(first, second));

        assertThat(verified()).isEqualTo(SsoConnectionHealth.HEALTHY);
    }

    @Test
    void aDisabledProviderIsReportedAndEnabledBySavingItsSettings() {

        createConnection("Acme SAML", IDP_ONE, List.of(first));
        disable(aliasOf(created.getLast()));

        assertThat(verified()).isEqualTo(SsoConnectionHealth.UNHEALTHY);

        var settings = new UpdateSsoConnectionRequest("Acme SAML", List.of(first), IdpProvider.GENERIC_SAML, null,
                new SsoProviderConfig(null, metadataFor(IDP_ONE)));
        OrganizationScope.runAs(organizationId, () -> connections.update(created.getLast().id(), settings));

        assertThat(verified()).isEqualTo(SsoConnectionHealth.HEALTHY);
    }

    @Test
    void aConnectionNamedLikeADeletedOneTakesAnAliasOfItsOwn() {

        createConnection("Acme SAML", IDP_ONE, List.of());
        var deleted = created.removeLast();
        var before = aliasOf(deleted);
        delete(deleted);

        createConnection("Acme SAML", IDP_ONE, List.of());

        assertThat(aliasOf(created.getLast())).isNotEqualTo(before);
    }

    private void actAsAnotherOrganization() {

        organizationId = organizationId + "next";
        registerOrganization();
        when(claimsReader.read()).thenReturn(IdentityClaims.builder().userId("admin-next")
                .organizationId(organizationId).displayName("Bea Min").email("bea@" + second).build());
    }

    private void registerOrganization() {
        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) "
                + "VALUES (?, ?, 'ENTERPRISE', now(), now())", organizationId, organizationId);
    }

    private void vouchFor(String domain, Long connectionId) {
        jdbc.update(
                "UPDATE sso_email_domain_claim SET proof_method = 'MICROSOFT_DIRECTORY', "
                        + "vouched_by_connection_id = ? WHERE organization_id = ? AND domain = ?",
                connectionId, organizationId, domain);
    }

    private String aliasOf(Created connection) {
        return OrganizationScope.runAs(connection.organizationId(), () -> connections.one(connection.id()))
                .keycloakIdpAlias();
    }

    private SsoConnectionHealth verified() {
        return OrganizationScope.runAs(organizationId, () -> connections.verify(created.getLast().id())).health();
    }

    private void disable(String alias) {

        var path = "/admin/realms/" + REALM + "/identity-provider/instances/" + alias;
        var stored = (ObjectNode) keycloak.get().uri(path).retrieve().body(JsonNode.class);
        stored.put("enabled", false);
        keycloak.put().uri(path).contentType(MediaType.APPLICATION_JSON).body(stored).retrieve().toBodilessEntity();
    }

    private void outdate(String alias, String importer) {

        var path = "/admin/realms/" + REALM + "/identity-provider/instances/" + alias + "/mappers";
        var stored = keycloak.get().uri(path).retrieve().body(JsonNode.class).valueStream()
                .filter(mapper -> importer.equals(mapper.get("name").asString())).findFirst().orElseThrow();
        ((ObjectNode) stored.get("config")).put("syncMode", "FORCE");
        keycloak.put().uri(path + "/" + stored.get("id").asString()).contentType(MediaType.APPLICATION_JSON)
                .body(stored).retrieve().toBodilessEntity();
    }

    private void delete(Created connection) {

        when(claimsReader.read()).thenReturn(IdentityClaims.builder().userId("admin").displayName("Ada Min")
                .organizationId(connection.organizationId()).email("ada@" + second).build());
        OrganizationScope.runAs(connection.organizationId(), () -> connections.delete(connection.id()));
    }

    private record Created(String organizationId, Long id) {
    }

    private void renameAndDeclare(String displayName, List<String> domains) {

        var id = created.getLast().id();
        OrganizationScope.runAs(organizationId,
                () -> connections.updateDetails(id, new UpdateConnectionDetailsRequest(displayName, domains)));
    }

    // -------------------------------------------------------------------------
    // Provisioning, through the service the console calls
    // -------------------------------------------------------------------------

    private void createConnection(String displayName, String ssoUrl, List<String> domains) {

        var request = new CreateSsoConnectionRequest(SsoProtocol.SAML, displayName, domains, IdpProvider.GENERIC_SAML,
                null, new SsoProviderConfig(null, metadataFor(ssoUrl)));
        created.add(new Created(organizationId,
                OrganizationScope.runAs(organizationId, () -> connections.create(request)).id()));
    }

    /**
     * The realm outlives this class and every other Keycloak test shares it, so the identity providers these drives
     * provision are removed rather than left for the suite to step around. {@code cleanup.sql} reaches Postgres only.
     */
    @AfterEach
    void removeTheProvidersFromTheSharedRealm() {

        created.forEach(this::delete);
        created.clear();
        leftInTheRealm.forEach(path -> keycloak.delete().uri(path).retrieve().toBodilessEntity());
        leftInTheRealm.clear();
    }

    /**
     * What a customer uploads. The certificate is never dereferenced at redirect time, so the fixture's placeholder is
     * enough; the SSO URL is the part under test, because it is what identifies the connection a member landed on.
     */
    private static String metadataFor(String ssoUrl) {

        return """
                <EntityDescriptor entityID="%s" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
                  <IDPSSODescriptor>
                    <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                      <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                    <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                        Location="%s"/>
                  </IDPSSODescriptor>
                </EntityDescriptor>""".formatted(ssoUrl, ssoUrl);
    }

    private void proveDomain(String domain) {

        insertClaim(domain, Instant.now());
    }

    private void claimDomain(String domain) {

        insertClaim(domain, null);
    }

    private void insertClaim(String domain, Instant verifiedAt) {

        var now = Instant.now();
        jdbc.update("""
                INSERT INTO sso_email_domain_claim
                    (organization_id, domain, token, verified_at, created_at, updated_at, version)
                VALUES (?, ?, ?, ?, ?, ?, 0)
                """, organizationId, domain, "token-" + domain,
                verifiedAt == null ? null : java.sql.Timestamp.from(verifiedAt), java.sql.Timestamp.from(now),
                java.sql.Timestamp.from(now));
    }

    // -------------------------------------------------------------------------
    // What a member actually experiences
    // -------------------------------------------------------------------------

    /**
     * Types {@code email} at the realm's identity-first sign-in and reports where it took them: the SSO URL of the
     * identity provider they were handed to, or {@link #NOT_ROUTED} when the realm answered with its own password form
     * instead.
     */
    private String land(String email) throws IOException {

        try (var web = new WebClient()) {
            web.getOptions().setThrowExceptionOnScriptError(false);
            web.getOptions().setThrowExceptionOnFailingStatusCode(false);
            web.getOptions().setCssEnabled(false);
            // Off so the broker's self-submitting POST form is read rather than followed to a host that does not exist.
            web.getOptions().setJavaScriptEnabled(false);

            var page = openSignIn(web);
            var form = loginForm(page);
            ((HtmlInput) form.getInputByName("username")).setValue(email);
            HtmlElement submit = form.getFirstByXPath(".//*[@type='submit']");
            HtmlPage landed = submit.click();

            assertThat(landed.getUrl().toString()).as("left the container after submitting the address")
                    .startsWith(SharedKeycloak.baseUrl());
            return destinationOf(landed);
        }
    }

    /**
     * The SPA client enforces PKCE S256. Without a challenge Keycloak error-redirects to the SPA's own callback, and a
     * developer's dev stack listening on that port then starts its own sign-in against a different Keycloak entirely -
     * so the drive reads another server's login page and reports whatever that server does. Both the challenge and the
     * assertion below exist because that is exactly what happened while this feature was being probed.
     */
    private static HtmlPage openSignIn(WebClient web) throws IOException {

        var authUrl = SharedKeycloak.issuer(REALM) + "/protocol/openid-connect/auth?client_id=" + SPA_CLIENT
                + "&response_type=code&scope=openid&redirect_uri=" + enc(APP_REDIRECT)
                + "&state=drive&nonce=drive&code_challenge_method=S256&code_challenge=" + s256(randomUrlSafe());

        HtmlPage page = web.getPage(authUrl);
        assertThat(page.getUrl().toString()).as("left the container - another Keycloak answered instead")
                .startsWith(SharedKeycloak.baseUrl());
        return page;
    }

    private static HtmlForm loginForm(HtmlPage page) {

        HtmlForm form = page.getFirstByXPath("//form[@id='kc-form-login']");
        assertThat(form).as("no sign-in form: %s", summarise(page)).isNotNull();
        return form;
    }

    /**
     * A routed member is handed Keycloak's SAML POST-binding page, whose single form posts the AuthnRequest to the
     * customer's SSO URL. An unrouted one is handed the realm's own password step, which is what the members of an
     * unbound domain used to see for an account that has no password.
     *
     * <p>
     * The password field is asserted rather than inferred from the absence of a form action. Anything else Keycloak
     * might answer with - an error page, a rate-limit notice, a realm misconfiguration - also has no {@code https}
     * action, and reading all of those as "not routed" would let the control in the first drive pass while proving
     * nothing about routing at all. The container serves {@code http}, so no page it renders can fake the routed answer
     * either.
     */
    private static String destinationOf(HtmlPage page) {

        HtmlForm posted = page.getFirstByXPath("//form[@action]");
        var action = posted == null ? "" : posted.getAttribute("action");
        if (action.startsWith("https://")) {
            return action;
        }
        assertThat(page.<HtmlInput>getFirstByXPath("//input[@type='password']"))
                .as("neither routed nor asked for a password: %s", summarise(page)).isNotNull();
        return NOT_ROUTED;
    }

    private static String summarise(HtmlPage page) {

        var body = page.asNormalizedText().replaceAll("\\s+", " ").trim();
        return body.length() > 160 ? body.substring(0, 160) : body;
    }

    private static String randomUrlSafe() {

        var bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String s256(String verifier) {

        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String enc(String value) {

        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
