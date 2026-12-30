package dev.axonia.broker.adapter.in.web;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.broker.api.ConnectionReadiness;
import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.CreateSsoConnectionRequest;
import dev.axonia.broker.application.ParsedSamlFields;
import dev.axonia.broker.application.SsoConnectionService;
import dev.axonia.broker.application.SuccessionLinkView;
import dev.axonia.broker.application.SuccessionService;
import dev.axonia.broker.domain.BadSsoMetadataException;
import dev.axonia.broker.domain.BrokerVerificationException;
import dev.axonia.broker.domain.ConnectionRoute;
import dev.axonia.broker.domain.ConnectionSuccession;
import dev.axonia.broker.domain.SecretExpiry;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.broker.domain.SsoConnection;
import dev.axonia.broker.domain.SsoConnectionHealth;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.broker.domain.SuccessionMatchedBy;
import dev.axonia.identity.api.GraphConsent;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;

@WebMvcTest(controllers = SsoConnectionController.class)
// Pinned: application.properties defaults are the live realm since the props reorganisation; this
// test asserts URL composition, not whichever environment the defaults currently point at.
@TestPropertySource(properties = {"axonia.idp.keycloak.base-url=http://localhost:8081",
        "axonia.idp.keycloak.realm=axonia-dev"})
class SsoConnectionControllerTest extends ControllerTestSupport {

    /**
     * A minimal document {@link dev.axonia.broker.application.SamlMetadataParser} accepts: an entity id, an
     * {@code IDPSSODescriptor} carrying one signing certificate, and one supported binding.
     *
     * <p>
     * Single-quoted attributes so it embeds in a JSON string literal without escaping, and on one line so it is one
     * JSON string. It is here because a binding fixture claiming to be a body the domain accepts has to be one:
     * {@code <EntityDescriptor/>}, which it was, is refused as unparseable, so the test documented the opposite of what
     * it exercised and would have gone on passing had the parser's contract moved underneath it.
     */
    private static final String PARSEABLE_METADATA = "<EntityDescriptor entityID='https://idp.acme/sso' "
            + "xmlns='urn:oasis:names:tc:SAML:2.0:metadata'><IDPSSODescriptor><KeyDescriptor use='signing'>"
            + "<KeyInfo xmlns='http://www.w3.org/2000/09/xmldsig#'><X509Data>"
            + "<X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>"
            + "<SingleSignOnService Binding='urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST' "
            + "Location='https://idp.acme/saml/sso'/></IDPSSODescriptor></EntityDescriptor>";

    @MockitoBean
    private SsoConnectionService service;

    @MockitoBean
    private SuccessionService successions;

    @MockitoBean
    private AuthorizationGate gate;

    @Test
    void list_returns200AndDelegatesToService() {

        // given
        var conn = new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-okta", IdpProvider.GENERIC_OIDC, null, SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null, null, null, null,
                List.of("acme.example"), List.of(), null, null, null, ConnectionReadiness.NOT_REACHABLE, null, null,
                false, null, null, null, null, null, SecretExpiry.UNKNOWN, null, null, null);
        when(service.list()).thenReturn(List.of(conn));

        // when
        var actual = mvc.get().uri("/axonia/sso/connections");

        // then
        actual.assertThat().hasStatusOk();
        verify(service).list();
    }

    @Test
    void list_forbidden_returns403() {

        // given
        doThrow(new ForbiddenException("no permission")).when(service).list();

        // when
        var actual = mvc.get().uri("/axonia/sso/connections");

        // then
        actual.assertThat().hasStatus(403);
    }

    @Test
    void one_returns200AndDelegatesToService() {

        // given
        var conn = new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-okta", IdpProvider.GENERIC_OIDC, null, SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null, null, null, null,
                List.of("acme.example"), List.of(), ConnectionTestOutcome.PASSED, null, null, ConnectionReadiness.LIVE,
                true, Instant.parse("2026-07-17T00:00:00Z"), true, null, null, null, null, null, SecretExpiry.UNKNOWN,
                null, null, null);
        when(service.one(1L)).thenReturn(conn);

        // when
        var actual = mvc.get().uri("/axonia/sso/connections/1");

        // then
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$.readiness").isEqualTo("LIVE");
        verify(service).one(1L);
    }

    /**
     * The three credential facts the console's panel is written against, pinned on the response body rather than only
     * on the model {@code SsoConnectionServiceTest} builds.
     *
     * <p>
     * Not redundant with those: the console's zod schema makes {@code oidcSecretExpiry} required and deliberately does
     * not default it, so a rename or an omission here does not degrade one connection, it refuses the parse of every
     * connection at once and drops the whole SSO page to its error state. The frontend's fixtures are hand-written from
     * this shape, so nothing on that side would catch it either.
     */
    @Test
    void one_carriesTheStoredCredentialFactsOnTheWire() {

        // given
        when(service.one(1L))
                .thenReturn(oidcConnectionWith("client-1", SecretExpiry.DATED, Instant.parse("2027-03-12T00:00:00Z")));

        // when
        var actual = mvc.get().uri("/axonia/sso/connections/1");

        // then
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$.providerClientId").isEqualTo("client-1");
        actual.assertThat().bodyJson().extractingPath("$.oidcSecretExpiry").isEqualTo("DATED");
        actual.assertThat().bodyJson().extractingPath("$.oidcSecretExpiresAt").isEqualTo("2027-03-12T00:00:00Z");
    }

    /**
     * The route shape the console's zod schema codes against, pinned on the response body: a rename of any of the five
     * properties refuses the parse of every connection at once rather than degrading one.
     */
    @Test
    void one_carriesEveryRouteOnTheWire() {

        // given
        var route = new ConnectionRoute("acme.co.uk", "acme-okta--acme-co-uk", ConnectionTestOutcome.FAILED,
                "ACCESS_DENIED", Instant.parse("2026-09-09T09:00:00Z"));
        when(service.one(1L)).thenReturn(connectionRouting(List.of(route)));

        // when
        var actual = mvc.get().uri("/axonia/sso/connections/1");

        // then
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$.routes[0].domain").isEqualTo("acme.co.uk");
        actual.assertThat().bodyJson().extractingPath("$.routes[0].keycloakIdpAlias")
                .isEqualTo("acme-okta--acme-co-uk");
        actual.assertThat().bodyJson().extractingPath("$.routes[0].lastTestOutcome").isEqualTo("FAILED");
        actual.assertThat().bodyJson().extractingPath("$.routes[0].lastTestDetail").isEqualTo("ACCESS_DENIED");
        actual.assertThat().bodyJson().extractingPath("$.routes[0].lastTestAt").isEqualTo("2026-09-09T09:00:00Z");
    }

    private static SsoConnection connectionRouting(List<ConnectionRoute> routes) {

        return new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta", SsoConnectionStatus.ENABLED,
                List.of("acme.example", "acme.co.uk"), "acme-okta", IdpProvider.GENERIC_OIDC, null,
                SsoConnectionHealth.HEALTHY, null, Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null,
                null, null, null, routes.stream().map(ConnectionRoute::domain).toList(), routes, null, null, null,
                ConnectionReadiness.NOT_REACHABLE, null, null, false, null, null, null, null, null,
                SecretExpiry.UNKNOWN, null, null, null);
    }

    @Test
    void one_forbidden_returns403() {

        // given
        doThrow(new ForbiddenException("no permission")).when(service).one(1L);

        // when
        var actual = mvc.get().uri("/axonia/sso/connections/1");

        // then
        actual.assertThat().hasStatus(403);
    }

    @Test
    void one_notFound_returns404() {

        // given
        doThrow(new NotFoundException("SSO connection not found: 1")).when(service).one(1L);

        // when
        var actual = mvc.get().uri("/axonia/sso/connections/1");

        // then
        actual.assertThat().hasStatus(404);
    }

    @Test
    void create_returns201AndDelegatesToService() {

        // given
        var conn = new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-okta", IdpProvider.GENERIC_OIDC, null, SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null, null, null, null,
                List.of("acme.example"), List.of(), null, null, null, ConnectionReadiness.NOT_REACHABLE, null, null,
                false, null, null, null, null, null, SecretExpiry.UNKNOWN, null, null, null);
        when(service.create(any())).thenReturn(conn);

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content(
                """
                        {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":["acme.example"],
                         "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}""");

        // then
        actual.assertThat().hasStatus(201);
        verify(service).create(any());
    }

    @Test
    void create_brokerVerificationFailure_returns502() {

        // given
        when(service.create(any())).thenThrow(new BrokerVerificationException(
                "user profile does not declare attribute groups imported by groups-importer"));

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content(
                """
                        {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":["acme.example"],
                         "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}""");

        // then
        actual.assertThat().hasStatus(502);
    }

    @Test
    void create_missingDisplayName_returns400() {

        // when - displayName is blank (violates @NotBlank)
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content(
                """
                        {"protocol":"OIDC","displayName":"","emailDomains":["acme.example"],
                         "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}""");

        // then
        actual.assertThat().hasStatus(400);
    }

    @Test
    void create_nullEmailDomains_returns400() {

        // when - emailDomains is null (violates @NotNull)
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content(
                """
                        {"protocol":"OIDC","displayName":"Acme Okta",
                         "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}""");

        // then
        actual.assertThat().hasStatus(400);
    }

    @Test
    void create_nullProviderConfig_returns400() {

        // when - providerConfig is absent/null (violates @NotNull on CreateSsoConnectionRequest)
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":["acme.example"]}""");

        // then - bean validation rejects before service is called → 400, not 500
        actual.assertThat().hasStatus(400);
    }

    @Test
    void update_returns200AndDelegatesToService() {

        // given
        var conn = new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta Updated", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-okta", IdpProvider.GENERIC_OIDC, null, SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null, null, null, null,
                List.of("acme.example"), List.of(), null, null, null, ConnectionReadiness.NOT_REACHABLE, null, null,
                false, null, null, null, null, null, SecretExpiry.UNKNOWN, null, null, null);
        when(service.update(eq(1L), any())).thenReturn(conn);

        // when
        var actual = mvc.put().uri("/axonia/sso/connections/{id}", 1L).contentType(MediaType.APPLICATION_JSON).content(
                """
                        {"displayName":"Acme Okta Updated","emailDomains":["acme.example"],
                         "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}""");

        // then
        actual.assertThat().hasStatusOk();
        verify(service).update(eq(1L), any());
    }

    /**
     * The route that exists because {@link SsoConnectionService#update} cannot be reached without the credential. Its
     * body carries no {@code providerConfig} at all, which is the point of it.
     */
    @Test
    void updateDetails_returns200AndDelegatesToService() {

        // given
        var conn = new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-okta", IdpProvider.GENERIC_OIDC, null, SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null, null, null, null,
                List.of("acme.example"), List.of(), null, null, null, ConnectionReadiness.NOT_REACHABLE, null, null,
                false, null, null, null, null, null, SecretExpiry.UNKNOWN, null, null, null);
        when(service.updateDetails(eq(1L), any())).thenReturn(conn);

        // when
        var actual = mvc.put().uri("/axonia/sso/connections/{id}/details", 1L).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"displayName":"Acme Okta","emailDomains":["acme.example"]}""");

        // then
        actual.assertThat().hasStatusOk();
        verify(service).updateDetails(eq(1L), any());
    }

    // ── succession ────────────────────────────────────────────────────────────

    @Test
    void declareSuccession_returns200AndDelegatesToTheSuccessionService() {

        // given
        var declared = ConnectionSuccession.builder().predecessorConnectionId(2L).predecessorDisplayName("Acme Okta")
                .closesAt(Instant.parse("2026-12-01T00:00:00Z")).open(true).rewrites(Map.of("new.ch", "old.ch"))
                .build();
        when(successions.declare(eq(1L), any())).thenReturn(declared);

        // when
        var actual = mvc.put().uri("/axonia/sso/connections/{id}/succession", 1L)
                .contentType(MediaType.APPLICATION_JSON).content(
                        """
                                {"predecessorConnectionId":2,"closesAt":"2026-12-01T00:00:00Z","rewrites":{"new.ch":"old.ch"}}""");

        // then
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$.open").isEqualTo(true);
        verify(successions).declare(eq(1L), any());
    }

    /**
     * The predecessor is required, and required before the service is reached: a declaration naming nothing would be a
     * window with no predecessor clause, which is the one shape address matching must never run under.
     */
    @Test
    void declareSuccession_rejectsADeclarationNamingNoPredecessor() {

        // when
        var actual = mvc.put().uri("/axonia/sso/connections/{id}/succession", 1L)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"closesAt":"2026-12-01T00:00:00Z","rewrites":{}}""");

        // then
        actual.assertThat().hasStatus(400);
        verify(successions, never()).declare(any(), any());
    }

    /**
     * A rewrite entry with no value on the other side of it. The compact constructor runs inside Jackson, before bean
     * validation, so a {@code Map.copyOf} there would have thrown an unhandled {@link NullPointerException} and
     * answered 500 for what is plainly a malformed request.
     */
    @Test
    void declareSuccession_rejectsARewriteWithNoDomainOnTheOtherSide() {

        // when
        var actual = mvc.put().uri("/axonia/sso/connections/{id}/succession", 1L)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"predecessorConnectionId":2,"closesAt":"2026-12-01T00:00:00Z","rewrites":{"new.ch":null}}""");

        // then - a bean-validation refusal naming the field, not a deserialization failure and not a 500
        actual.assertThat().hasStatus(400).bodyText().contains("rewrites");
        verify(successions, never()).declare(any(), any());
    }

    /** A refused declaration is the customer's mistake to see, so it comes back as a 400 with its own message. */
    @Test
    void declareSuccession_refused_returns400() {

        // given
        doThrow(new ValidationException("SSO_SUCCESSION_SELF", "a connection cannot succeed itself: Acme Entra"))
                .when(successions).declare(eq(1L), any());

        // when
        var actual = mvc.put().uri("/axonia/sso/connections/{id}/succession", 1L)
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"predecessorConnectionId":1,"closesAt":"2026-12-01T00:00:00Z","rewrites":{}}""");

        // then
        actual.assertThat().hasStatus(400);
    }

    @Test
    void closeSuccession_returns204AndDelegatesToTheSuccessionService() {

        // when
        var actual = mvc.delete().uri("/axonia/sso/connections/{id}/succession", 1L);

        // then
        actual.assertThat().hasStatus(204);
        verify(successions).close(1L);
    }

    @Test
    void successionLinks_returns200AndDelegatesToTheSuccessionService() {

        // given
        var view = new SuccessionLinkView("sub-ada", "Ada Lovelace", "ada@old.ch", "ada@new.ch",
                SuccessionMatchedBy.REWRITTEN_ADDRESS, Instant.parse("2026-09-11T09:00:00Z"));
        when(successions.links(1L, "", 0, 20)).thenReturn(new PageImpl<>(List.of(view), PageRequest.of(0, 20), 1));

        // when
        var actual = mvc.get().uri("/axonia/sso/connections/{id}/succession/links", 1L).exchange();

        // then
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$.content[0].matchedBy")
                .isEqualTo("REWRITTEN_ADDRESS");
        actual.assertThat().bodyJson().extractingPath("$.content[0].displayName").isEqualTo("Ada Lovelace");
        actual.assertThat().bodyJson().extractingPath("$.content[0].currentAddress").isEqualTo("ada@new.ch");
        verify(successions).links(1L, "", 0, 20);
    }

    @Test
    void successionLinks_pagesAndSearchesTheMatches() {

        // given
        when(successions.links(7L, "okafor", 1, 50)).thenReturn(Page.empty());

        // when
        var actual = mvc.get().uri("/axonia/sso/connections/7/succession/links?q=okafor&page=1&size=50").exchange();

        // then - a non-default size, so a controller that hardcoded 20 would fail this
        actual.assertThat().hasStatusOk();
        verify(successions).links(7L, "okafor", 1, 50);
    }

    @Test
    void successionLinks_refusesAPageSizeNobodyCouldRender() {

        assertThat(mvc.get().uri("/axonia/sso/connections/7/succession/links?size=5000")).hasStatus(400);
    }

    @Test
    void undoSuccessionLink_returns204AndDelegatesToTheSuccessionService() {

        // when
        var actual = mvc.delete().uri("/axonia/sso/connections/{id}/succession/links/{userId}", 1L, "sub-ada");

        // then
        actual.assertThat().hasStatus(204);
        verify(successions).undo(1L, "sub-ada");
    }

    /** A match nobody recorded is the administrator's mistake to see, not a silent success. */
    @Test
    void undoSuccessionLink_unknownMatch_returns404() {

        // given
        doThrow(new NotFoundException("no succession match is recorded for sub-ada on connection 1")).when(successions)
                .undo(1L, "sub-ada");

        // when
        var actual = mvc.delete().uri("/axonia/sso/connections/{id}/succession/links/{userId}", 1L, "sub-ada");

        // then
        actual.assertThat().hasStatus(404);
    }

    @Test
    void updateDetails_rejectsABlankNameBeforeReachingTheService() {

        // when
        var actual = mvc.put().uri("/axonia/sso/connections/{id}/details", 1L).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"displayName":"  ","emailDomains":[]}""");

        // then
        actual.assertThat().hasStatus(400);
        verify(service, never()).updateDetails(any(), any());
    }

    @Test
    void delete_returns204AndDelegatesToService() {

        // when
        var actual = mvc.delete().uri("/axonia/sso/connections/{id}", 1L);

        // then
        actual.assertThat().hasStatus(204);
        verify(service).delete(1L);
    }

    @Test
    void verify_returns200AndDelegatesToService() {

        // given
        var conn = new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-okta", IdpProvider.GENERIC_OIDC, null, SsoConnectionHealth.UNHEALTHY,
                "user profile attribute groups must be multivalued", Instant.parse("2026-07-17T00:00:00Z"),
                GraphConsent.UNKNOWN, null, null, null, null, List.of("acme.example"), List.of(), null, null, null,
                ConnectionReadiness.NOT_REACHABLE, null, null, false, null, null, null, null, null,
                SecretExpiry.UNKNOWN, null, null, null);
        when(service.verify(1L)).thenReturn(conn);

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/1/verify");

        // then
        actual.assertThat().hasStatusOk();
        verify(service).verify(1L);
    }

    @Test
    void checkGraphConsent_returns200AndDelegatesToService() {

        // given
        var conn = new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Entra", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-entra", IdpProvider.ENTRA, "tenant-a", SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.GRANTED, null,
                Instant.parse("2026-07-17T00:00:00Z"),
                "https://login.microsoftonline.com/tenant-a/adminconsent?client_id=app-client-id",
                Instant.parse("2026-07-17T00:00:00Z"), List.of("acme.example"), List.of(), null, null, null,
                ConnectionReadiness.NOT_REACHABLE, null, null, false, null, null, null, null, null,
                SecretExpiry.UNKNOWN, null, null, null);
        when(service.checkGraphConsent(1L)).thenReturn(conn);

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/1/graph-consent/check");

        // then
        actual.assertThat().hasStatusOk();
        verify(service).checkGraphConsent(1L);
    }

    @Test
    void checkGraphConsent_forbidden_returns403() {

        // given - the service enforces sso:write before touching the repository or Entra
        doThrow(new ForbiddenException("no permission")).when(service).checkGraphConsent(1L);

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/1/graph-consent/check");

        // then
        actual.assertThat().hasStatus(403);
    }

    @Test
    void checkIssuer_returns200AndDelegatesToService() {

        // given
        when(service.checkIssuer(1L)).thenReturn(connectionWith(true, Instant.parse("2026-09-05T09:00:00Z"), false));

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/1/check-issuer");

        // then
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$.issuerReachable").isEqualTo(true);
        verify(service).checkIssuer(1L);
    }

    /**
     * Null is "never checked" and false is "checked, nothing answered". The two must stay distinguishable across the
     * API boundary, which means the field is present and null rather than omitted.
     */
    @Test
    void one_carriesAnUncheckedIssuerAsNullRatherThanOmittingIt() {

        // given
        when(service.one(1L)).thenReturn(connectionWith(null, null, false));

        // when
        var actual = mvc.get().uri("/axonia/sso/connections/1");

        // then
        actual.assertThat().hasStatusOk().bodyJson().hasPathSatisfying("$.issuerReachable",
                v -> v.assertThat().isNull());
    }

    @Test
    void checkIssuer_forbidden_returns403() {

        // given - the service enforces sso:write before anything leaves for the customer's provider
        doThrow(new ForbiddenException("no permission")).when(service).checkIssuer(1L);

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/1/check-issuer");

        // then
        actual.assertThat().hasStatus(403);
    }

    @Test
    void checkIssuer_anotherOrganizationsConnection_returns404() {

        // given
        doThrow(new NotFoundException("SSO connection not found: 99")).when(service).checkIssuer(99L);

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/99/check-issuer");

        // then
        actual.assertThat().hasStatus(404);
    }

    private static SsoConnection connectionWith(Boolean issuerReachable, Instant issuerCheckedAt,
            boolean callbackHandedOver) {

        return new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-okta", IdpProvider.GENERIC_OIDC, null, SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null, null, null, null,
                List.of("acme.example"), List.of(), null, null, null, ConnectionReadiness.NOT_REACHABLE,
                issuerReachable, issuerCheckedAt, callbackHandedOver, null, null, null, null, null,
                SecretExpiry.UNKNOWN, null, null, null);
    }

    @Test
    void parseMetadata_returns200AndDelegatesToService() {

        // given
        when(service.parseMetadata(any())).thenReturn(
                new ParsedSamlFields("https://idp.example.com", "https://idp.example.com/sso", List.of("MIICertData")));

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/parse-metadata").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"xml":"<EntityDescriptor/>"}""");

        // then
        actual.assertThat().hasStatusOk();
        verify(service).parseMetadata("<EntityDescriptor/>");
    }

    @Test
    void spMetadata_returns200WithKeycloakRealmUrls() {

        // when
        var actual = mvc.get().uri("/axonia/sso/sp-metadata");

        // then - keycloakBaseUrl=http://localhost:8081, realm=axonia-dev pinned on this class
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$.entityId")
                .isEqualTo("http://localhost:8081/realms/axonia-dev");
        actual.assertThat().bodyJson().extractingPath("$.metadataUrl")
                .isEqualTo("http://localhost:8081/realms/axonia-dev/protocol/saml/descriptor");
    }

    @Test
    void spMetadata_omitsRealmLevelAcsUrl() {

        // when
        var actual = mvc.get().uri("/axonia/sso/sp-metadata");

        // then - the ACS endpoint is per brokered connection, so no realm-level value may be published
        actual.assertThat().hasStatusOk().bodyJson().doesNotHavePath("$.acsUrl");
    }

    @Test
    void parseMetadata_badXml_returns400() {

        // given
        doThrow(new BadSsoMetadataException("missing entityID")).when(service).parseMetadata(any());

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/parse-metadata").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"xml":"<invalid/>"}""");

        // then
        actual.assertThat().hasStatus(400);
    }

    @Test
    void spMetadata_forbidden_returns403() {

        // given
        doThrow(new ForbiddenException("no permission")).when(gate).requirePermission(SsoAccess.READ);

        // when
        var actual = mvc.get().uri("/axonia/sso/sp-metadata");

        // then
        actual.assertThat().hasStatus(403);
    }

    /**
     * A metadata paste is a document, not a stream: a body larger than any real IdP metadata is refused at the edge.
     * Asserting the {@code field} (not just the status) proves the 400 comes from {@code xml}'s own {@code @Size}
     * rather than from some unrelated cause that happens to also fail validation.
     */
    @Test
    void aSamlMetadataPasteLargerThanTheCapIsRefused() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/parse-metadata").contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(Map.of("xml", "x".repeat(1_000_001))));

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field").isEqualTo("xml");
    }

    @Test
    void anAadTenantIdThatIsNotAGuidIsRefused() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON)
                .content(createBodyWithTenant("not-a-guid"));

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field").isEqualTo("aadTenantId");
    }

    /**
     * The newest fields on the API's public surface, bound from a real request body.
     *
     * <p>
     * Nothing else can catch a wrong JSON property name here: every other assertion in this slice constructs
     * {@code SsoProviderConfig} in Java and so restates the record component from the same side of the boundary. This
     * is the contract the console codes against, and a typo in either name would have shipped green.
     *
     * <p>
     * Two bodies rather than one, because no single valid body carries both. A generic SAML connection supplies its own
     * descriptor URL and has no application id; an Entra connection derives the URL and is refused outright if it sends
     * one. Posting both together would bind fine against a mocked service while being a request the domain rejects.
     */
    @Test
    void aDescriptorUrlIsBoundFromTheRequestBody() {

        // given
        when(service.create(any())).thenReturn(samlConnection());

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"SAML","displayName":"Acme SAML","emailDomains":["acme.example"],
                 "provider":"GENERIC_SAML",
                 "providerConfig":{"samlMetadataUrl":"https://idp.acme/metadata"}}""");

        // then
        actual.assertThat().hasStatus(201);
        var captor = ArgumentCaptor.forClass(CreateSsoConnectionRequest.class);
        verify(service).create(captor.capture());
        assertThat(captor.getValue().providerConfig().samlMetadataUrl()).isEqualTo("https://idp.acme/metadata");
    }

    @Test
    void anApplicationIdIsBoundFromTheRequestBody() {

        // given
        when(service.create(any())).thenReturn(samlConnection());

        // when - the shape an Entra SAML body really has: a pasted document, a directory, and the application id
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"SAML","displayName":"Acme Entra","emailDomains":["acme.example"],
                 "provider":"ENTRA","aadTenantId":"11111111-1111-1111-1111-111111111111",
                 "providerConfig":{"samlMetadataXml":"%s",
                  "samlApplicationId":"22222222-2222-2222-2222-222222222222"}}""".formatted(PARSEABLE_METADATA));

        // then
        actual.assertThat().hasStatus(201);
        var captor = ArgumentCaptor.forClass(CreateSsoConnectionRequest.class);
        verify(service).create(captor.capture());
        assertThat(captor.getValue().providerConfig().samlApplicationId())
                .isEqualTo("22222222-2222-2222-2222-222222222222");
    }

    /**
     * The wire contract for the credential's expiry, which is the only place it is stated.
     *
     * <p>
     * Every other assertion about these two fields builds {@code SsoProviderConfig} in Java and so restates the record
     * component from the same side of the boundary. What is pinned here is what the console has to send: the property
     * names {@code secretExpiry} and {@code secretExpiresAt}, the plain uppercase enum name rather than a lowercase
     * code, and an ISO-8601 instant. A rename on either side would otherwise ship green and the panel would post a body
     * the server silently read as stating nothing.
     */
    @Test
    void theSecretExpiryAndItsDateAreBoundFromTheRequestBody() {

        // given
        when(service.create(any())).thenReturn(oidcConnection());

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":["acme.example"],
                 "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec",
                  "secretExpiry":"DATED","secretExpiresAt":"2027-03-12T00:00:00Z"}}}""");

        // then
        actual.assertThat().hasStatus(201);
        var captor = ArgumentCaptor.forClass(CreateSsoConnectionRequest.class);
        verify(service).create(captor.capture());
        assertThat(captor.getValue().providerConfig().oidc())
                .extracting(SsoProviderConfig.OidcConfig::secretExpiry, SsoProviderConfig.OidcConfig::secretExpiresAt)
                .containsExactly(SecretExpiry.DATED, Instant.parse("2027-03-12T00:00:00Z"));
    }

    /**
     * Both fields are optional on the wire, which is what makes every body written before they existed go on binding.
     * They arrive as null, and the service is what turns that into {@code UNKNOWN}.
     */
    @Test
    void aBodyStatingNothingAboutTheSecretBindsBothFieldsAsNull() {

        // given
        when(service.create(any())).thenReturn(oidcConnection());

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content(
                """
                        {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":["acme.example"],
                         "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}""");

        // then
        actual.assertThat().hasStatus(201);
        var captor = ArgumentCaptor.forClass(CreateSsoConnectionRequest.class);
        verify(service).create(captor.capture());
        assertThat(captor.getValue().providerConfig().oidc())
                .extracting(SsoProviderConfig.OidcConfig::secretExpiry, SsoProviderConfig.OidcConfig::secretExpiresAt)
                .containsExactly(null, null);
    }

    /** The {@code @Size} on the new URL field, exercised on the path an oversized value really arrives through. */
    @Test
    void aDescriptorUrlLargerThanTheCapIsRefused() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"SAML","displayName":"Acme SAML","emailDomains":["acme.example"],
                 "providerConfig":{"samlMetadataUrl":"%s"}}""".formatted("x".repeat(2049)));

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field")
                .isEqualTo("providerConfig.samlMetadataUrl");
        verify(service, never()).create(any());
    }

    /** The same cap on the application id, which is interpolated into a derived URL and so is bounded too. */
    @Test
    void anApplicationIdLargerThanTheCapIsRefused() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"SAML","displayName":"Acme SAML","emailDomains":["acme.example"],
                 "providerConfig":{"samlApplicationId":"%s"}}""".formatted("x".repeat(65)));

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field")
                .isEqualTo("providerConfig.samlApplicationId");
        verify(service, never()).create(any());
    }

    private static SsoConnection oidcConnectionWith(String providerClientId, SecretExpiry expiry, Instant expiresAt) {

        return new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-okta", IdpProvider.GENERIC_OIDC, null, SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null, null, null, null,
                List.of("acme.example"), List.of(), null, null, null, ConnectionReadiness.NOT_REACHABLE, null, null,
                false, null, null, null, null, providerClientId, expiry, expiresAt, null, null);
    }

    private static SsoConnection oidcConnection() {

        return new SsoConnection(1L, "default", SsoProtocol.OIDC, "Acme Okta", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-okta", IdpProvider.GENERIC_OIDC, null, SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null, null, null, null,
                List.of("acme.example"), List.of(), null, null, null, ConnectionReadiness.NOT_REACHABLE, null, null,
                false, null, null, null, null, null, SecretExpiry.UNKNOWN, null, null, null);
    }

    private static SsoConnection samlConnection() {

        return new SsoConnection(2L, "default", SsoProtocol.SAML, "Acme SAML", SsoConnectionStatus.ENABLED,
                List.of("acme.example"), "acme-saml", IdpProvider.ENTRA, null, SsoConnectionHealth.HEALTHY, null,
                Instant.parse("2026-07-17T00:00:00Z"), GraphConsent.UNKNOWN, null, null, null, null,
                List.of("acme.example"), List.of(), null, null, null, ConnectionReadiness.NOT_REACHABLE, null, null,
                false, null, null, null, null, null, SecretExpiry.UNKNOWN, null, null, null);
    }

    /**
     * Proves the {@code @Valid} on {@code providerConfig} actually cascades into {@code SsoProviderConfig}: this is the
     * write path (create/update), distinct from {@code parse-metadata}'s own cap tested above. Before this test nothing
     * exercised {@code samlMetadataXml}'s {@code @Size} on the path an oversized paste really arrives through, so a
     * silently ineffective {@code @Valid} would have stayed green.
     */
    @Test
    void aSamlMetadataPasteOnCreateLargerThanTheCapIsRefused() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"SAML","displayName":"Acme Okta","emailDomains":["acme.example"],
                 "providerConfig":{"samlMetadataXml":"%s"}}""".formatted("x".repeat(1_000_001)));

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field")
                .isEqualTo("providerConfig.samlMetadataXml");
        verify(service, never()).create(any());
    }

    /**
     * Proves the {@code @Valid} cascade reaches {@code OidcConfig}'s own constraints, not only
     * {@code SsoProviderConfig}'s.
     */
    @Test
    void aBlankOidcClientSecretOnCreateIsRefused() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":["acme.example"],
                 "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":""}}}""");

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field")
                .isEqualTo("providerConfig.oidc.clientSecret");
        verify(service, never()).create(any());
    }

    /**
     * The wire contract that changed when the issuer stopped being unconditionally required.
     *
     * <p>
     * An empty issuer used to be a {@code @NotBlank} refusal, answered with {@code field_invalid} and a {@code field}
     * naming it, and it never reached the service. Whether one is required now depends on {@code provider}, which no
     * field constraint can see, so the body is accepted by validation and refused by the domain instead - a coded 400
     * with no {@code field} at all. Both halves are asserted: that the request reaches the service, which is the part
     * the removed constraint changed, and the shape of the refusal the console then reads.
     */
    @Test
    void aBlankOidcIssuerOnCreateReachesTheServiceAndIsRefusedWithACode() {

        // given
        when(service.create(any())).thenThrow(new ValidationException("SSO_ISSUER_INVALID",
                "An issuer is required for provider " + IdpProvider.GENERIC_OIDC
                        + " - it is the address the customer's users are sent to sign in "
                        + "at. Only a provider federating a Microsoft directory has one derived for it, from "
                        + "aadTenantId."));

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":["acme.example"],
                 "provider":"GENERIC_OIDC",
                 "providerConfig":{"oidc":{"issuer":"","clientId":"abc","clientSecret":"sec"}}}""");

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.code").isEqualTo("SSO_ISSUER_INVALID");
        verify(service).create(any());
    }

    @Test
    void aDisplayNameLongerThanTheCapIsRefused() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"OIDC","displayName":"%s","emailDomains":["acme.example"],
                 "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}"""
                .formatted("a".repeat(101)));

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field").isEqualTo("displayName");
    }

    @Test
    void moreThanTwentyEmailDomainsIsRefused() {

        // given
        var domains = IntStream.range(0, 21).mapToObj(i -> "\"d" + i + ".example\"").collect(Collectors.joining(","));

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content("""
                {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":[%s],
                 "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}"""
                .formatted(domains));

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field").isEqualTo("emailDomains");
    }

    @Test
    void aBlankEmailDomainElementIsRefused() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections").contentType(MediaType.APPLICATION_JSON).content(
                """
                        {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":[""],
                         "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}""");

        // then
        actual.assertThat().hasStatus(400);
        verify(service, never()).create(any());
    }

    @Test
    void aBlankParseMetadataXmlIsRefused() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/parse-metadata").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"xml":""}""");

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field").isEqualTo("xml");
    }

    // ── sign-in test: mint and record (roadmap 0047) ──────────────────────────

    @Test
    void mintTestTicket_withNoBodyMintsForTheBaseAlias() {

        // given - a request carrying no body at all, which means the base alias
        when(service.mintTestTicket(7L, null))
                .thenReturn(new SsoConnectionService.TestTicket("axt_abc", Instant.parse("2026-09-05T10:15:00Z")));

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-ticket").exchange();

        // then
        actual.assertThat().hasStatus(201).bodyJson().extractingPath("$.ticket").isEqualTo("axt_abc");
        actual.assertThat().bodyJson().extractingPath("$.expiresAt").isEqualTo("2026-09-05T10:15:00Z");
        verify(service).mintTestTicket(7L, null);
    }

    /** The wire contract a row's "Test sign-in" codes against: the property is {@code alias}, and it round-trips. */
    @Test
    void mintTestTicket_handsTheRouteAliasInTheBodyToTheService() {

        // given
        when(service.mintTestTicket(7L, "acme-okta--acme-co-uk"))
                .thenReturn(new SsoConnectionService.TestTicket("axt_route", Instant.parse("2026-09-09T10:15:00Z")));

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-ticket").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"alias":"acme-okta--acme-co-uk"}""");

        // then
        actual.assertThat().hasStatus(201).bodyJson().extractingPath("$.ticket").isEqualTo("axt_route");
        verify(service).mintTestTicket(7L, "acme-okta--acme-co-uk");
    }

    /** An empty object and an explicit null both mean the base alias, exactly as no body does. */
    @Test
    void mintTestTicket_anEmptyOrNullAliasMintsForTheBaseAlias() {

        // given
        when(service.mintTestTicket(7L, null))
                .thenReturn(new SsoConnectionService.TestTicket("axt_abc", Instant.parse("2026-09-05T10:15:00Z")));

        // when
        mvc.post().uri("/axonia/sso/connections/7/test-ticket").contentType(MediaType.APPLICATION_JSON).content("{}")
                .assertThat().hasStatus(201);
        mvc.post().uri("/axonia/sso/connections/7/test-ticket").contentType(MediaType.APPLICATION_JSON).content("""
                {"alias":null}""").assertThat().hasStatus(201);

        // then
        verify(service, times(2)).mintTestTicket(7L, null);
    }

    /** The domain's refusal of an alias the connection does not route, in the coded-400 shape the console reads. */
    @Test
    void mintTestTicket_anAliasTheConnectionDoesNotRoute_returns400WithTheCode() {

        // given
        when(service.mintTestTicket(7L, "acme-nobody")).thenThrow(new ValidationException("SSO_TEST_ROUTE_UNKNOWN",
                "The connection routes nothing through the alias acme-nobody."));

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-ticket").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"alias":"acme-nobody"}""");

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.code").isEqualTo("SSO_TEST_ROUTE_UNKNOWN");
    }

    /** The alias column is varchar(255); a longer value is refused at the edge before the service sees it. */
    @Test
    void mintTestTicket_anOversizedAlias_returns400() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-ticket").contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(Map.of("alias", "a".repeat(256))));

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field").isEqualTo("alias");
        verify(service, never()).mintTestTicket(any(), any());
    }

    @Test
    void mintTestTicket_forbidden_returns403() {

        // given
        doThrow(new ForbiddenException("no permission")).when(service).mintTestTicket(7L, null);

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-ticket");

        // then
        actual.assertThat().hasStatus(403);
    }

    /**
     * Minting is refused without a bearer, and the recording endpoint below is not. The asymmetry is the feature: one
     * hands out a credential and needs standing, the other is presented one by a browser that has none.
     */
    @Test
    void mintTestTicket_withNoBearer_returns401() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-ticket").with(anonymous());

        // then
        actual.assertThat().hasStatus(401);
        verify(service, never()).mintTestTicket(any(), any());
    }

    @Test
    void recordTestResult_returns204AndDelegatesToService() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-result").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"ticket":"axt_abc","token":"eyJ-token"}""");

        // then
        actual.assertThat().hasStatus(204);
        verify(service).recordTestResult("axt_abc", "eyJ-token", null);
    }

    /**
     * The route is anonymous by design - see {@link dev.axonia.shared.configuration.SecurityConfig}. The sign-in test
     * runs in a browser that holds no axonia session, because Keycloak refuses to start a second one where it does, so
     * a verdict that needed a bearer could never be recorded at all.
     */
    @Test
    void recordTestResult_isRecordedWithNoBearerAtAll() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-result").with(anonymous())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"ticket":"axt_abc","token":"eyJ-token"}""");

        // then
        actual.assertThat().hasStatus(204);
        verify(service).recordTestResult("axt_abc", "eyJ-token", null);
    }

    /** The path id is the route's shape; the ticket is what selects the connection the verdict lands on. */
    @Test
    void recordTestResult_carriesNoConnectionIdFromThePath() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/999/test-result").with(anonymous())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"ticket":"axt_abc","failureDetail":"access_denied"}""");

        // then
        actual.assertThat().hasStatus(204);
        verify(service).recordTestResult("axt_abc", null, "access_denied");
    }

    @Test
    void recordTestResult_spentTicket_returns404() {

        // given
        doThrow(new NotFoundException("This test link is no longer valid.")).when(service).recordTestResult(any(),
                any(), any());

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-result").with(anonymous())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"ticket":"axt_spent","token":"eyJ-token"}""");

        // then
        actual.assertThat().hasStatus(404);
    }

    @Test
    void recordTestResult_blankTicket_returns400() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-result").with(anonymous())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"ticket":"","token":"eyJ-token"}""");

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field").isEqualTo("ticket");
        verify(service, never()).recordTestResult(any(), any(), any());
    }

    /** The body is read before the ticket is ever looked at, on a route anybody may call. */
    @Test
    void recordTestResult_oversizedToken_returns400() {

        // when
        var actual = mvc.post().uri("/axonia/sso/connections/7/test-result").with(anonymous())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(Map.of("ticket", "axt_abc", "token", "e".repeat(8_001))));

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.field").isEqualTo("token");
        verify(service, never()).recordTestResult(any(), any(), any());
    }

    private static String createBodyWithTenant(String aadTenantId) {

        return """
                {"protocol":"OIDC","displayName":"Acme Okta","emailDomains":["acme.example"],"aadTenantId":"%s",
                 "providerConfig":{"oidc":{"issuer":"https://acme.okta.com","clientId":"abc","clientSecret":"sec"}}}"""
                .formatted(aadTenantId);
    }
}
