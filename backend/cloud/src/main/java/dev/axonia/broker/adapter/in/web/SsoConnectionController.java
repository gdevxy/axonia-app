package dev.axonia.broker.adapter.in.web;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.broker.application.CreateSsoConnectionRequest;
import dev.axonia.broker.application.DeclareSuccessionRequest;
import dev.axonia.broker.application.ParsedSamlFields;
import dev.axonia.broker.application.SsoConnectionService;
import dev.axonia.broker.application.SuccessionLinkView;
import dev.axonia.broker.application.SuccessionService;
import dev.axonia.broker.application.UpdateConnectionDetailsRequest;
import dev.axonia.broker.application.UpdateSsoConnectionRequest;
import dev.axonia.broker.domain.ConnectionSuccession;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.broker.domain.SsoConnection;
import dev.axonia.shared.api.security.AnonymousPost;

/**
 * REST surface for self-service SSO connection management.
 *
 * <p>
 * All mutating and read endpoints are permission-gated - enforced in {@link SsoConnectionService} via {@code sso:read}
 * / {@code sso:write} on the {@link AuthorizationGate}. The {@code GET /sso/sp-metadata} endpoint is gated here because
 * it is a pure URL computation with no service call.
 */
@RestController
@RequestMapping("/${spring.application.name}")
public class SsoConnectionController {

    private final SsoConnectionService service;
    private final SuccessionService successions;
    private final AuthorizationGate gate;

    /**
     * The realm's own base address, composed by the property resolver rather than by this class, because the two halves
     * are never wanted apart here: every use of either is this concatenation.
     */
    private final String realmBase;

    SsoConnectionController(SsoConnectionService service, SuccessionService successions, AuthorizationGate gate,
            @Value("${axonia.idp.keycloak.base-url}/realms/${axonia.idp.keycloak.realm}") String realmBase) {
        this.service = service;
        this.successions = successions;
        this.gate = gate;
        this.realmBase = realmBase;
    }

    /** Lists all SSO connections for the caller's Organization. Requires {@code sso:read}. */
    @GetMapping("/sso/connections")
    List<SsoConnection> list() {

        return service.list();
    }

    /**
     * One connection, with the per-step state the console's guided setup reads its ticks from. Requires
     * {@code sso:read}.
     */
    @GetMapping("/sso/connections/{id}")
    SsoConnection one(@PathVariable Long id) {

        return service.one(id);
    }

    /**
     * Creates a new SSO connection (DRAFT → broker → ENABLED). Requires {@code sso:write}.
     *
     * <p>
     * Supply OIDC config ({@code providerConfig.oidc}) or raw SAML metadata XML
     * ({@code providerConfig.samlMetadataXml}) matching the declared {@code protocol}.
     *
     * <p>
     * {@code provider} is optional and defaults to the generic entry for the declared {@code protocol}
     * ({@code GENERIC_OIDC} or {@code GENERIC_SAML}); when it is {@code ENTRA} a non-blank {@code aadTenantId} is
     * required and {@code providerConfig.oidc.issuer} must be omitted, because it is derived from that tenant.
     */
    @PostMapping("/sso/connections")
    @ResponseStatus(HttpStatus.CREATED)
    SsoConnection create(@Valid @RequestBody CreateSsoConnectionRequest request) {

        return service.create(request);
    }

    /**
     * Updates an existing SSO connection. Protocol cannot change. Requires {@code sso:write}.
     */
    @PutMapping("/sso/connections/{id}")
    SsoConnection update(@PathVariable Long id, @Valid @RequestBody UpdateSsoConnectionRequest request) {

        return service.update(id, request);
    }

    /**
     * Updates only what the customer typed: the connection's name and the email domains it declares. Requires
     * {@code sso:write}.
     *
     * <p>
     * Separate from {@link #update} because that one replaces the connection and demands the provider credential again.
     * A stored secret is never returned, so a console cannot satisfy it to fix a name or declare a domain that has just
     * been proved. Nothing here reaches the credential, moves a tick or changes the status.
     */
    @PutMapping("/sso/connections/{id}/details")
    SsoConnection updateDetails(@PathVariable Long id, @Valid @RequestBody UpdateConnectionDetailsRequest request) {

        return service.updateDetails(id, request);
    }

    /**
     * Declares that people arriving through this connection are the people who used to arrive through another of the
     * Organization's, until the window given closes. Requires {@code sso:write}.
     *
     * <p>
     * Re-declaring replaces the standing declaration, which is how an administrator extends a window or corrects a
     * domain rewrite. Which predecessors and which rewrites are acceptable is {@link SuccessionService#declare}'s to
     * decide, and two of those refusals are the backend half of the feature's security argument rather than ordinary
     * input validation.
     */
    @PutMapping("/sso/connections/{id}/succession")
    ConnectionSuccession declareSuccession(@PathVariable Long id,
            @Valid @RequestBody DeclareSuccessionRequest request) {

        return successions.declare(id, request);
    }

    /**
     * Ends the window now, whatever its end date said, and takes the relaxation back out of Keycloak - out of the
     * providers this write reaches, which is not always all of them. Requires {@code sso:write}.
     *
     * <p>
     * The members it already matched keep their accounts and stay listed: closing ends the matching, not what it
     * decided.
     *
     * <p>
     * It reaches the providers of the connection's currently routable domains. {@code SuccessionService.reprovision}
     * names which aliases can outlast this call, for how long, and what still bounds them; nothing here should be read
     * as covering every provider unconditionally.
     */
    @DeleteMapping("/sso/connections/{id}/succession")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void closeSuccession(@PathVariable Long id) {

        successions.close(id);
    }

    /**
     * One page of the members this succession recognised, whether or not its window is still open. Requires
     * {@code sso:read}.
     *
     * <p>
     * Closing ends the matching, not the record of what it decided, so the list outlives the window: an administrator
     * who ends a migration can still see who it moved, and undo any one of them.
     */
    @GetMapping("/sso/connections/{id}/succession/links")
    Page<SuccessionLinkView> successionLinks(@PathVariable Long id,
            @RequestParam(required = false, defaultValue = "") String q,
            @RequestParam(required = false, defaultValue = "0") @Min(0) int page,
            @RequestParam(required = false, defaultValue = "20") @Min(1) @Max(100) int size) {

        return successions.links(id, q, page, size);
    }

    /**
     * Takes one member's arrival back off the account it was joined to. Requires {@code sso:write}.
     *
     * <p>
     * {@link SuccessionService#undo} states the limit this has: the identity link is reversible, the actions taken
     * under it are not.
     */
    @DeleteMapping("/sso/connections/{id}/succession/links/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void undoSuccessionLink(@PathVariable Long id, @PathVariable String userId) {

        successions.undo(id, userId);
    }

    /** Removes the SSO connection from the broker and the database. Requires {@code sso:write}. */
    @DeleteMapping("/sso/connections/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable Long id) {

        service.delete(id);
    }

    /**
     * Re-verifies the connection's provisioning against the identity broker and returns it with refreshed health.
     * Requires {@code sso:write}.
     */
    @PostMapping("/sso/connections/{id}/verify")
    SsoConnection verify(@PathVariable Long id) {

        return service.verify(id);
    }

    /**
     * Re-reads whether axonia's Graph app holds admin consent in this connection's Entra tenant, and returns the
     * connection with the refreshed verdict. Requires {@code sso:write}.
     *
     * <p>
     * Separate from {@code /verify} because consent belongs to the customer's tenant rather than to the broker
     * connection: it is checkable while a connection is still a DRAFT, which is when an administrator is doing the
     * Entra setup and most needs the answer.
     */
    @PostMapping("/sso/connections/{id}/graph-consent/check")
    SsoConnection checkGraphConsent(@PathVariable Long id) {

        return service.checkGraphConsent(id);
    }

    /**
     * Re-asks whether anything answers where this connection says its identity provider lives, and returns the
     * connection with the refreshed verdict. Requires {@code sso:write}.
     *
     * <p>
     * Separate from {@code /verify} for the reason {@code /graph-consent/check} is: verification asks the broker
     * whether Keycloak is provisioned as this connection's spec says, which is a question about our own realm and is
     * meaningless before the connection has been brokered at all. This asks the customer's provider, needs no broker
     * connection to exist, and is answerable on a DRAFT - which is when an administrator is typing an issuer and most
     * needs to know it is wrong.
     */
    @PostMapping("/sso/connections/{id}/check-issuer")
    SsoConnection checkIssuer(@PathVariable Long id) {

        return service.checkIssuer(id);
    }

    /**
     * Mints a single-use ticket authorising one brokered sign-in test of this connection. Requires {@code sso:write}.
     *
     * <p>
     * Minted here, before the walk, rather than checked on the way back. The reason is not the one first written down
     * here: the test does <strong>not</strong> replace the caller's own Keycloak session. Measured 2026-09-05 against
     * Keycloak 26.7.3, a brokered sign-in carrying {@code prompt=login} in a browser that already holds a session is
     * refused with {@code HTTP 400} and {@code error="different_user_authenticated"}, and the caller's cookie, server
     * session and refresh token all survive untouched.
     *
     * <p>
     * The shape survives the correction, for the reason that measurement actually establishes. A test that cannot run
     * where the administrator is signed in has to run somewhere they are not, a private window or a colleague's browser
     * inside the customer's directory. There is no axonia session there at all, so there is no {@code sso:write} on the
     * way back to gate the write with, and there never was going to be. See {@code ConnectionTestTickets}.
     *
     * <p>
     * The body is optional and so is its one field: an absent or null alias means the connection's base alias. Naming
     * an alias tests that route instead, because every routed domain is served by an identity provider of its own with
     * its own reply URL, and only a sign-in through that alias proves it. An alias the connection does not route is
     * refused with {@code SSO_TEST_ROUTE_UNKNOWN}.
     */
    @PostMapping("/sso/connections/{id}/test-ticket")
    @ResponseStatus(HttpStatus.CREATED)
    SsoConnectionService.TestTicket mintTestTicket(@PathVariable Long id,
            @Valid @RequestBody(required = false) TestTicketRequest request) {

        return service.mintTestTicket(id, request == null ? null : request.alias());
    }

    /**
     * A sign-in test's verdict arrives from a browser holding no session at all, which is the point of the test, since
     * Keycloak refuses to start a second session where one is already held; the single-use ticket in the body is the
     * authorisation, minted while the administrator was still signed in (see {@code ConnectionTestTickets}). Without
     * this permit the callback would 401 and no test could ever report anything.
     */
    @Bean
    static AnonymousPost testResultIsAnonymous() {

        return new AnonymousPost("/sso/connections/*/test-result");
    }

    /**
     * Records what a brokered sign-in test found, authorised by the ticket rather than by the caller. Anonymous by
     * design - see {@link #testResultIsAnonymous()}: the browser that ran the test holds no axonia session, which is
     * the whole reason the test could run there at all.
     *
     * <p>
     * The token is verified against the realm's own signing keys, never trusted as claims already parsed at the edge: a
     * passing verdict stamps {@code tenantProvedAt}, which decides both Graph access and email-domain ownership, so it
     * rests on a signature rather than on an assertion made by another of our own components.
     *
     * <p>
     * {@code id} is on the path for the route's shape alone. It selects nothing: the ticket names the connection the
     * verdict lands on, because the caller holding the ticket holds no standing to be trusted with a connection id.
     */
    @PostMapping("/sso/connections/{id}/test-result")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void recordTestResult(@PathVariable Long id, @Valid @RequestBody TestResultRequest request) {

        service.recordTestResult(request.ticket(), request.token(), request.failureDetail());
    }

    /**
     * Parses a SAML IdP metadata XML string and returns the extracted fields, so that a pasted document can be read
     * back before it is saved. Requires {@code sso:write}.
     *
     * <p>
     * It fills nothing in: the Connect step calls this to show an administrator what axonia found in the paste in front
     * of them - the entity ID and the SSO URL, plus the fact that a signing certificate was present - and the paste
     * itself is still what the following save carries. Reading is therefore free of consequence, which is the point: a
     * document read here and rejected costs a glance rather than a stored connection that fails its next check for
     * reasons nobody can see.
     */
    @PostMapping("/sso/connections/parse-metadata")
    ParsedSamlFields parseMetadata(@Valid @RequestBody ParseMetadataRequest request) {

        return service.parseMetadata(request.xml());
    }

    /**
     * Returns the realm-level identity of Axonia as a SAML Service Provider: its entity ID and the URL its SP metadata
     * document is published at. Requires {@code sso:read}.
     *
     * <p>
     * These are the only SP facts that hold for the realm as a whole. The assertion consumer (ACS) URL is deliberately
     * absent: Keycloak consumes assertions per brokered connection at {@code {entityId}/broker/{alias}/endpoint}, so
     * there is no correct realm-level value for it. The UI composes that URL per connection.
     */
    @GetMapping("/sso/sp-metadata")
    SpMetadata spMetadata() {

        gate.requirePermission(SsoAccess.READ);
        return new SpMetadata(realmBase, realmBase + "/protocol/saml/descriptor");
    }

    // ── Controller-local DTOs ──────────────────────────────────────────────────

    record ParseMetadataRequest(@NotBlank @Size(max = 1_000_000) String xml) {
    }

    /**
     * What one sign-in test came back with. Exactly one of {@code token} and {@code failureDetail} is expected to carry
     * anything, and neither is trusted: the token is checked against the realm's signing keys, and
     * {@code failureDetail} is an OAuth error code that {@link ConnectionTestFailure#reportedAs} maps to a bounded
     * reason code before anything is stored. Both are capped because this endpoint is anonymous and its body is read
     * before the ticket is ever looked at.
     */
    record TestResultRequest(@NotBlank @Size(max = 200) String ticket, @Size(max = 8_000) String token,
            @Size(max = 200) String failureDetail) {
    }

    /**
     * Which of the connection's routes a sign-in test is for. Capped at the width of
     * {@code sso_connection_test_ticket.keycloak_idp_alias}; null means the base alias.
     */
    record TestTicketRequest(@Size(max = 255) String alias) {
    }

    record SpMetadata(String entityId, String metadataUrl) {
    }
}
