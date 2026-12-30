package dev.axonia.hub.application;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import dev.axonia.DedicatedPostgresContainer;
import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.community.api.CommunityRole;
import dev.axonia.community.application.MembershipService;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.IdentityAccounts;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.privacy.application.AccountErasure;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Erases one member from a hub end to end: real Postgres, real transactions, real erasers, and - critically - the real
 * {@code axonia_app} role rather than the Testcontainers superuser. Following the {@code RlsStackIsolationTest} recipe
 * (Flyway migrates as the superuser; the app datasource connects as {@code axonia_app}), a Testcontainers owner would
 * bypass every RLS policy by table ownership, so an {@code OrganizationScope.runAs} that were entered after
 * {@code MemberPurge.eraseFrom}'s {@code @Transactional} boundary had already opened its connection - inert, exactly
 * the defect a prior task's review caught - would pass here too, unless the reads and writes are actually RLS-checked.
 * Under {@code axonia_app} they are: a broken wrap surfaces as a row-level-security violation (an INSERT whose
 * {@code organization_id} cannot satisfy the WITH CHECK policy because {@code app.current_org} was never set) or as
 * silently-invisible rows (a SELECT/DELETE that matches nothing), either of which fails this test loudly instead of
 * passing on wiring that would leak in production.
 *
 * <p>
 * Only the three identity-provider ports are mocked ({@link OrganizationMembershipSource},
 * {@link IdentityOrganizations}, {@link IdentityAccounts}) - outbound calls to Keycloak, unavailable to this test. Hub
 * creation and joining go through the real, public {@link HubService} rather than the hub module's other application
 * classes, so this cross-module fixture setup only ever reaches another module through its public surface.
 */
@SpringBootTest
@ActiveProfiles("DEV")
@Testcontainers
class MemberErasureIntegrationTest {

    @Container
    static final DedicatedPostgresContainer PG = new DedicatedPostgresContainer();

    @DynamicPropertySource
    static void dataSourceProps(DynamicPropertyRegistry registry) {
        // Flyway migrates as the superuser - creates schema, axonia_app role, and RLS policies.
        registry.add("spring.flyway.url", PG::getJdbcUrl);
        registry.add("spring.flyway.user", PG::getUsername);
        registry.add("spring.flyway.password", PG::getPassword);

        // The app datasource connects as the least-privilege role, subject to RLS - overriding the jdbc:tc scheme
        // and TC driver every other test's DEV profile uses.
        registry.add("spring.datasource.url", PG::getJdbcUrl);
        registry.add("spring.datasource.username", () -> "axonia_app");
        registry.add("spring.datasource.password", () -> "axonia_app");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    private static final String NEIGHBOUR = "neighbour-user";
    private static final String TARGET = "target-user";
    private static final AtomicInteger HUB_SEQ = new AtomicInteger();

    @Autowired
    private HubService hubService;

    @Autowired
    private MembershipService membershipService;

    @Autowired
    private AccountErasure accountErasure;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @MockitoBean
    private OrganizationMembershipSource memberships;

    @MockitoBean
    private IdentityOrganizations identityOrganizations;

    @MockitoBean
    private IdentityAccounts identityAccounts;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void erasesOneMemberFromAHubLeavingTheCommunityAndItsCountsIntact() {

        // given - a hub with a neighbour as its owner/organizer and a target as a plain member, each with a row in
        // several content tables
        when(identityOrganizations.createFreshHubOrganization(any(), any())).thenReturn("kc-org");
        when(identityOrganizations.ensureHubOrganization(any(), any())).thenReturn("kc-org");
        var hubId = createHubAs(NEIGHBOUR);
        joinHubAs(TARGET, hubId);
        seedFullMember(hubId, TARGET, 1);
        seedFullMember(hubId, NEIGHBOUR, 2);

        var loveBefore = loveTotal(hubId);
        var votesBefore = voteTotal(hubId);
        var attendanceBefore = attendanceTotal(hubId);
        var feedbackBefore = feedbackTotal(hubId);
        when(memberships.membershipsFor(TARGET)).thenReturn(List.of(new OrganizationMembership(hubId, "Erasure Hub")));

        // when
        accountErasure.erase(TARGET);

        // then - community history (love, votes, attendance, feedback) survives with its totals untouched, attributed
        // to a
        // surrogate rather than deleted
        assertThat(loveTotal(hubId)).isEqualTo(loveBefore);
        assertThat(voteTotal(hubId)).isEqualTo(votesBefore);
        assertThat(attendanceTotal(hubId)).isEqualTo(attendanceBefore);
        assertThat(feedbackTotal(hubId)).isEqualTo(feedbackBefore).isEqualTo(2);
        assertThat(feedbackFrom(hubId, TARGET)).isZero();
        // the target is gone...
        assertThat(identityUser(hubId, TARGET)).isEmpty();
        assertThat(membership(hubId, TARGET)).isEmpty();
        // ...the receipt proves it and holds no personal data...
        assertThat(receiptDeletedRowCounts(hubId)).singleElement().satisfies(count -> assertThat(count).isPositive());
        // ...the neighbour is untouched...
        assertThat(identityUser(hubId, NEIGHBOUR)).isPresent();
        assertThat(membership(hubId, NEIGHBOUR)).isPresent();
        // ...and Keycloak deletion ran last, once every hub had committed
        verify(identityAccounts).deleteAccount(TARGET);
    }

    /**
     * The guard-scoping property this task's review flagged as untested: {@code AccountErasure.preflight}'s per-org
     * {@code OrganizationScope.runAs} wrap is what lets it see a SOLE_OWNER blocker on an Organization that is not the
     * caller's own session hub. Without that wrap, the RLS-private {@code role_binding} row would simply be invisible
     * and the guard would report no blockers - permitting an erasure it must refuse. Run with no ambient org (the
     * security context is cleared before {@code erase} is called) so nothing here can accidentally pass because a real
     * session happened to be scoped to the blocking hub already.
     */
    @Test
    void eraseRefusesWhenTheSubjectIsStillTheSoleOwnerOfAnotherHub() {

        when(identityOrganizations.createFreshHubOrganization(any(), any())).thenReturn("kc-org");
        when(identityOrganizations.ensureHubOrganization(any(), any())).thenReturn("kc-org");

        // given - target solely owns one hub, and is a plain member (with real content) of a second
        var ownedHubId = createHubAs(TARGET);
        var memberHubId = createHubAs(NEIGHBOUR);
        joinHubAs(TARGET, memberHubId);
        seedFullMember(memberHubId, TARGET, 1);
        when(memberships.membershipsFor(TARGET)).thenReturn(List.of(new OrganizationMembership(ownedHubId, "Owned Hub"),
                new OrganizationMembership(memberHubId, "Member Hub")));
        SecurityContextHolder.clearContext();

        // when / then - the refusal names the right blocker, not just any ConflictException
        assertThatThrownBy(() -> accountErasure.erase(TARGET)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("SOLE_OWNER").hasMessageContaining(ownedHubId);

        // the guard fired before either hub's transaction ran: nothing was erased, nobody was signed out
        assertThat(identityUser(memberHubId, TARGET)).isPresent();
        verify(identityAccounts, never()).deleteAccount(TARGET);
    }

    /**
     * The full round trip finding 3 of the second review pass demanded: erasing a community's sole ORGANIZER must not
     * permanently strand it, because {@code changeRole}'s ordinary authorization is itself organizer-gated and nobody
     * would ever again qualify to promote a replacement. Here the sole organizer (target) holds no Owner binding at all
     * - the hub's Owner (neighbour) does, but has stepped back to a plain member - so
     * {@code AccountErasure.preflight}'s SOLE_OWNER guard does not fire for target and the erasure proceeds, leaving
     * the community organizer-less. The Owner then restores one through {@code changeRole}'s escape hatch, without ever
     * having been an organizer themselves at that point - proven against real RLS, since
     * {@code RoleBindingService.callerHoldsOwnerRole} reads the Owner role from the {@code role} table and the caller's
     * bindings from the {@code role_binding} table.
     */
    @Test
    void ownerRestoresAnOrganizerAfterErasureStrandsTheCommunity() {

        when(identityOrganizations.createFreshHubOrganization(any(), any())).thenReturn("kc-org");
        when(identityOrganizations.ensureHubOrganization(any(), any())).thenReturn("kc-org");

        // given - neighbour creates the hub (Owner + sole organizer), target joins and is promoted alongside them,
        // then neighbour steps back down to a plain member, leaving target as the sole organizer
        var hubId = createHubAs(NEIGHBOUR);
        joinHubAs(TARGET, hubId);
        authenticateAsInOrg(NEIGHBOUR, hubId);
        membershipService.changeRole(hubId, TARGET, CommunityRole.ORGANIZER);
        membershipService.changeRole(hubId, NEIGHBOUR, CommunityRole.MEMBER);
        assertThat(organizerCount(hubId)).isEqualTo(1);

        when(memberships.membershipsFor(TARGET)).thenReturn(List.of(new OrganizationMembership(hubId, "Erasure Hub")));

        // when - target, the sole organizer but not an Owner, erases their account
        accountErasure.erase(TARGET);

        // then - the community is genuinely organizer-less: erasure did not refuse, and did not fabricate a replacement
        assertThat(organizerCount(hubId)).isZero();

        // and - the Owner (never an organizer at this point) restores one through the escape hatch
        authenticateAsInOrg(NEIGHBOUR, hubId);
        membershipService.changeRole(hubId, NEIGHBOUR, CommunityRole.ORGANIZER);
        assertThat(organizerCount(hubId)).isEqualTo(1);
        assertThat(role(hubId, NEIGHBOUR)).contains(CommunityRole.ORGANIZER);
    }

    /**
     * Each hub needs a distinct name: public hubs claim a name-derived vanity address, unique across the whole realm,
     * and this class provisions more than one hub across its test methods sharing one Postgres instance.
     */
    private String createHubAs(String subject) {
        authenticateAs(subject);
        var hub = hubService.create(new CreateHubRequest("Erasure Hub " + subject + "-" + HUB_SEQ.incrementAndGet(),
                "Sweep fixture", HubVisibility.PUBLIC));
        return hub.id();
    }

    private void joinHubAs(String subject, String hubId) {
        authenticateAs(subject);
        hubService.join(hubId);
    }

    private static void authenticateAs(String subject) {
        var jwt = Jwt.withTokenValue("token-" + subject).header("alg", "none").subject(subject).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    /**
     * {@code changeRole} is an org-scoped self-serve operation, unlike hub create/join: it needs an {@code org} claim.
     */
    private static void authenticateAsInOrg(String subject, String hubId) {
        var jwt = Jwt.withTokenValue("token-" + subject + "-" + hubId).header("alg", "none").subject(subject)
                .claim("org", hubId).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    /**
     * One row each in identity_user, recognized_contribution + contribution_love, topic + topic_vote, and
     * community_session + session_attendance + session_feedback, all attributed to {@code userId} - enough for the
     * totals asserted above to be non-vacuous.
     */
    private void seedFullMember(String hubId, String userId, long contributionSeq) {
        OrganizationScope.runAs(hubId, () -> {
            var communityId = jdbc.queryForObject("SELECT id FROM communities WHERE organization_id = :org",
                    Map.of("org", hubId), Long.class);

            jdbc.update("INSERT INTO identity_user (organization_id, user_id, display_name, email, scim_id, arrival, "
                    + "created_at, updated_at, version) VALUES (:org, :user, :user, :user || '@example.test', "
                    + "'scim-' || :user, 'SYNCED', now(), now(), 0)", Map.of("org", hubId, "user", userId));

            var contributionId = jdbc.queryForObject(
                    "INSERT INTO recognized_contribution (organization_id, contribution_type, contribution_id, "
                            + "community_id, title, occurred_at, created_at, updated_at, version) "
                            + "VALUES (:org, 'ARTIFACT', :contributionSeq, :communityId, 'Erasure Test Contribution', "
                            + "now(), now(), now(), 0) RETURNING id",
                    Map.of("org", hubId, "contributionSeq", contributionSeq, "communityId", communityId), Long.class);
            jdbc.update(
                    "INSERT INTO contribution_love (organization_id, recognized_contribution_id, lover_user_id, "
                            + "created_at, updated_at, version) VALUES (:org, :contributionId, :user, now(), now(), 0)",
                    Map.of("org", hubId, "contributionId", contributionId, "user", userId));

            var topicId = jdbc.queryForObject(
                    "INSERT INTO topic (organization_id, community_id, title, description, proposer_user_id, "
                            + "status, created_at, updated_at, version) VALUES (:org, :communityId, "
                            + "'Erasure Test Topic', '', :user, 'PROPOSED', now(), now(), 0) RETURNING id",
                    Map.of("org", hubId, "communityId", communityId, "user", userId), Long.class);
            jdbc.update(
                    "INSERT INTO topic_vote (organization_id, topic_id, user_id, created_at, updated_at, version) "
                            + "VALUES (:org, :topicId, :user, now(), now(), 0)",
                    Map.of("org", hubId, "topicId", topicId, "user", userId));

            var sessionId = jdbc.queryForObject(
                    "INSERT INTO community_session (organization_id, community_id, status, scheduled_at, notes, "
                            + "recording_url, has_time, created_at, updated_at, version) VALUES (:org, :communityId, "
                            + "'COMPLETED', now() - interval '7 days', '', '', true, now(), now(), 0) RETURNING id",
                    Map.of("org", hubId, "communityId", communityId), Long.class);
            jdbc.update(
                    "INSERT INTO session_attendance (organization_id, session_id, user_id, created_at, updated_at, "
                            + "version) VALUES (:org, :sessionId, :user, now(), now(), 0)",
                    Map.of("org", hubId, "sessionId", sessionId, "user", userId));
            jdbc.update("INSERT INTO session_feedback (organization_id, session_id, user_id, enjoyed, learned, "
                    + "created_at, updated_at, version) VALUES (:org, :sessionId, :user, 9, 7, now(), now(), 0)",
                    Map.of("org", hubId, "sessionId", sessionId, "user", userId));
            return null;
        });
    }

    private long loveTotal(String hubId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc.queryForObject("SELECT count(*) FROM contribution_love WHERE organization_id = :org",
                        Map.of("org", hubId), Long.class));
    }

    private long voteTotal(String hubId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc.queryForObject("SELECT count(*) FROM topic_vote WHERE organization_id = :org",
                        Map.of("org", hubId), Long.class));
    }

    private long attendanceTotal(String hubId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc.queryForObject("SELECT count(*) FROM session_attendance WHERE organization_id = :org",
                        Map.of("org", hubId), Long.class));
    }

    private long feedbackTotal(String hubId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc.queryForObject("SELECT count(*) FROM session_feedback WHERE organization_id = :org",
                        Map.of("org", hubId), Long.class));
    }

    private long feedbackFrom(String hubId, String userId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc.queryForObject(
                        "SELECT count(*) FROM session_feedback WHERE organization_id = :org AND user_id = :user",
                        Map.of("org", hubId, "user", userId), Long.class));
    }

    private Optional<String> identityUser(String hubId, String userId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc.query("SELECT user_id FROM identity_user WHERE organization_id = :org AND user_id = :user",
                        Map.of("org", hubId, "user", userId), (rs, i) -> rs.getString(1)).stream().findFirst());
    }

    private Optional<String> membership(String hubId, String userId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc.query("SELECT user_id FROM memberships WHERE organization_id = :org AND user_id = :user",
                        Map.of("org", hubId, "user", userId), (rs, i) -> rs.getString(1)).stream().findFirst());
    }

    private List<Long> receiptDeletedRowCounts(String hubId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc.query("SELECT deleted_row_count FROM erasure_receipt WHERE organization_id = :org",
                        Map.of("org", hubId), (rs, i) -> rs.getLong(1)));
    }

    private long organizerCount(String hubId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc.queryForObject(
                        "SELECT count(*) FROM memberships WHERE organization_id = :org AND role = 'ORGANIZER'",
                        Map.of("org", hubId), Long.class));
    }

    private Optional<CommunityRole> role(String hubId, String userId) {
        return OrganizationScope.runAs(hubId,
                () -> jdbc
                        .query("SELECT role FROM memberships WHERE organization_id = :org AND user_id = :user",
                                Map.of("org", hubId, "user", userId), (rs, i) -> CommunityRole.valueOf(rs.getString(1)))
                        .stream().findFirst());
    }
}
