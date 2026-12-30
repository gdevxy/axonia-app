package dev.axonia;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.api.pat.MintPersonalAccessToken;
import dev.axonia.identity.api.pat.PersonalAccessTokens;
import dev.axonia.identity.application.UserService;
import dev.axonia.identity.application.scim.ScimTokens;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationLifecycleState;
import dev.axonia.organization.api.OrganizationRegistration;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * A suspended or closed Organization can do nothing. The claim is only as good as its weakest credential, so this
 * drives all three through the real filter chain: the browser's Keycloak JWT, an agent personal access token, and a
 * SCIM directory-sync token. The last two are precisely what an upstream, identity-provider-side switch would have left
 * running.
 *
 * <p>
 * Nothing in the application moves an Organization out of {@code ACTIVE}, so each test moves it in the database.
 *
 * <p>
 * The gate is exercised through the booted servlet chain rather than by constructing the filter, so this is also the
 * only thing in the suite that proves {@code OrganizationLifecycleFilterConfig} actually registers it, and registers it
 * in the right place. Delete that configuration and the refusals below answer 200; delete only its {@code setOrder} and
 * they still answer 403 while provisioning a profile into the Organization they just refused.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("DEV")
@Sql(scripts = {"/sql/cloud-cleanup.sql", "/sql/cleanup.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class SuspendedOrganizationIntegrationTest {

    private static final String MEMBER = "member-subject";
    private static final String MEMBER_EMAIL = "member@suspendable.example";
    private static final String SCIM_ERROR_SCHEMA = "urn:ietf:params:scim:api:messages:2.0:Error";

    /**
     * Each test gets its own Organization. The fixtures are committed, not rolled back, and {@code cleanup.sql} only
     * runs after the class, so one shared id would collide on the second test's registry insert - and a lifecycle left
     * over from the previous test would decide the next one.
     */
    private static final AtomicInteger ORGANIZATION_SEQUENCE = new AtomicInteger();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private OrganizationRegistry organizations;

    @Autowired
    private UserService users;

    @Autowired
    private PersonalAccessTokens personalAccessTokens;

    @Autowired
    private ScimTokens scimTokens;

    @Autowired
    private JdbcTemplate jdbc;

    private String organizationId;
    private String agentToken;
    private String scimToken;

    @BeforeEach
    void seedALiveOrganizationWithEveryCredential() {
        organizationId = "suspendable-acme-" + ORGANIZATION_SEQUENCE.incrementAndGet();

        OrganizationScope.runAs(organizationId, () -> organizations.register(OrganizationRegistration.builder()
                .id(organizationId).name("Suspendable Acme").kind(OrganizationKind.ENTERPRISE).build()));
        OrganizationScope.runAs(organizationId, () -> users.provision(IdentityClaims.builder().userId(MEMBER)
                .organizationId(organizationId).displayName("Mem Ber").email(MEMBER_EMAIL).build()));
        agentToken = OrganizationScope.runAs(organizationId, () -> personalAccessTokens
                .mint(new MintPersonalAccessToken(MEMBER, organizationId, "agent", Set.of("read"), null)));
        scimToken = OrganizationScope.runAs(organizationId, () -> scimTokens.generate(organizationId, "sync", null));
    }

    private void suspend() {
        moveTo(OrganizationLifecycleState.SUSPENDED);
    }

    private void moveTo(OrganizationLifecycleState state) {
        OrganizationScope.runAs(organizationId, () -> jdbc
                .update("UPDATE organization SET lifecycle_state = ? WHERE id = ?", state.name(), organizationId));
    }

    /**
     * The refusal's {@code code} must sit at the top level of the problem document, because that is the only place
     * {@code readProblem} in the frontend's api-client looks. A {@code contains("\"code\":...")} on the raw body cannot
     * tell that apart from {@code {"properties":{"code":...}}}, which is exactly what {@code ProblemDetail} serializes
     * to without Spring's Jackson mixin - and is exactly the shape the screen cannot read. So the path is pinned.
     */
    @ParameterizedTest
    @CsvSource({"SUSPENDED, organization_suspended", "CLOSED, organization_closed"})
    void refusesTheMembersBrowserSession(OrganizationLifecycleState state, String code) {
        moveTo(state);

        var actual = mvc.get().uri("/axonia/me").with(jwtFor(MEMBER));

        actual.assertThat().hasStatus(403).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    @ParameterizedTest
    @CsvSource({"SUSPENDED, organization_suspended", "CLOSED, organization_closed"})
    void refusesAnAgentToken(OrganizationLifecycleState state, String code) {
        moveTo(state);

        var actual = mvc.post().uri("/mcp").header("Authorization", "Bearer " + agentToken)
                .contentType(MediaType.APPLICATION_JSON).content("{}");

        // The code, not just the status: nothing enforces a token's scopes on the MCP surface yet, and the day
        // something does, a `read`-scoped POST would draw its own 403 from AuthorizationFilter and this test would
        // pass forever whether or not the lifecycle refuses agent tokens at all.
        actual.assertThat().hasStatus(403).bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    @ParameterizedTest
    @CsvSource({"SUSPENDED, organization_suspended", "CLOSED, organization_closed"})
    void refusesADirectorySyncToken(OrganizationLifecycleState state, String code) {
        moveTo(state);

        var actual = mvc.get().uri("/scim/v2/Users").header("Authorization", "Bearer " + scimToken);

        // ScimExceptionHandler renders every ScimException onto this same URN at whatever status it carries, so the
        // schema alone would not tell the lifecycle apart from some future 403-bearing SCIM error.
        actual.assertThat().hasStatus(403).bodyText().contains(SCIM_ERROR_SCHEMA);
        actual.assertThat().bodyJson().extractingPath("$.code").isEqualTo(code);
    }

    /**
     * The gate is registered one step ahead of {@code UserProvisioningFilter} so a suspended Organization is refused
     * before a profile is provisioned into it. Ordering is invisible to every other assertion here: drop the order and
     * the refusals still answer 403, while each one quietly writes an {@code identity_user} row into the Organization
     * it just refused. This is the only place in the suite that boots the real servlet chain, so it is the only place
     * that can pin it.
     */
    @Test
    void refusesBeforeProvisioningAProfileIntoTheSuspendedOrganization() {
        suspend();
        var stranger = "stranger-" + organizationId;

        mvc.get().uri("/axonia/me").with(jwtFor(stranger)).assertThat().hasStatus(403);

        assertThat(profileCount(stranger)).as("a refused request must not provision a profile").isZero();
    }

    /**
     * The public funnel is authorized by what the caller holds - a hub's public address, an invite code - never by the
     * Organization they stand in, and an anonymous visitor reaches all of it. A member whose own Organization has been
     * suspended must therefore not get less than a stranger: the alternative is telling somebody that their invitation
     * to an entirely different and perfectly healthy community is dead, which is both false and precisely the wedge the
     * escape hatch exists to prevent. Their bearer is on these requests because the app publishes it there, so this can
     * only be a carve-out in the gate; it cannot be papered over in the UI.
     */
    @Test
    void leavesTheAnonymousHubDirectoryOpenToASuspendedMember() {
        suspend();

        mvc.get().uri("/public/hubs").with(jwtFor(MEMBER)).assertThat().hasStatus(200);
    }

    /**
     * The {@code /public/} carve-out in {@code OrganizationLifecycleFilter} means nothing upstream of
     * {@code UserProvisioningFilter} has confirmed the Organization is live on this surface, so the provisioning filter
     * needs its own matching exemption. Without one, a stranger whose Organization is suspended - who has never made an
     * authenticated request before - would get a profile silently written into that suspended Organization the moment
     * they open a public hub page, exactly what
     * {@link #refusesBeforeProvisioningAProfileIntoTheSuspendedOrganization()} forbids on every other route. A per-test
     * unique stranger subject is required so the recently-seen debounce cache cannot mask a write that a shared subject
     * might already have made in an earlier test.
     */
    @Test
    void leavesNoProfileBehindWhenASuspendedMemberReachesAPublicRoute() {
        suspend();
        var stranger = "public-stranger-" + organizationId;

        mvc.get().uri("/public/hubs").with(jwtFor(stranger)).assertThat().hasStatus(200);

        assertThat(profileCount(stranger)).as("a public route must not provision a profile").isZero();
    }

    /**
     * A 404 rather than a 200 because seeding a live hub and a live invite here would prove nothing extra: reaching the
     * controller at all is the whole question, and only the gate could have answered 403 instead.
     */
    @Test
    void leavesTheHubPreviewAndInviteLandingOpenToASuspendedMember() {
        suspend();

        mvc.get().uri("/public/hubs/no-such-hub").with(jwtFor(MEMBER)).assertThat().hasStatus(404);
        mvc.get().uri("/public/invites/no-such-code").with(jwtFor(MEMBER)).assertThat().hasStatus(404);
    }

    @Test
    void returningToActiveRestoresEveryCredential() {
        suspend();

        moveTo(OrganizationLifecycleState.ACTIVE);

        mvc.get().uri("/axonia/me").with(jwtFor(MEMBER)).assertThat().hasStatus(200);
        mvc.get().uri("/scim/v2/Users").header("Authorization", "Bearer " + scimToken).assertThat().hasStatus(200);

        // Deliberately a status exclusion rather than a status: an empty JSON-RPC body is not a valid MCP call, and
        // coupling this to the transport's own error status would make it fail for reasons unrelated to suspension.
        // Both of the gate's refusal statuses are excluded - 403 for a suspended Organization, and 401 for one whose
        // registry row reads back empty - so a restore that leaves the surface dead cannot pass here either.
        var agent = mvc.post().uri("/mcp").header("Authorization", "Bearer " + agentToken)
                .contentType(MediaType.APPLICATION_JSON).content("{}").exchange();
        assertThat(agent.getResponse().getStatus()).isNotIn(401, 403);
    }

    private RequestPostProcessor jwtFor(String subject) {
        return jwt().jwt(token -> token.subject(subject).claim("org", organizationId));
    }

    private Long profileCount(String subject) {
        return OrganizationScope.runAs(organizationId,
                () -> jdbc.queryForObject(
                        "SELECT count(*) FROM identity_user WHERE organization_id = ? AND user_id = ?", Long.class,
                        organizationId, subject));
    }
}
