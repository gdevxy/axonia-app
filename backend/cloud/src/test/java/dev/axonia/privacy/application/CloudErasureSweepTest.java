package dev.axonia.privacy.application;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.hub.application.CreateHubRequest;
import dev.axonia.hub.application.HubService;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.IdentityAccounts;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;

import static dev.axonia.privacy.application.ErasureSweepFixtures.OWNER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Layer 4 over the union: {@link ErasureSweepTest}'s sweep, with a Hub-founded fixture that also plants a row in every
 * closed table a member's erasure reaches.
 */
@SpringBootTest
@ActiveProfiles("DEV")
@Sql(scripts = {"/sql/cloud-cleanup.sql", "/sql/cleanup.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
class CloudErasureSweepTest {

    private static final String TARGET = "sweep-target";
    private static final String NAME = "Erasure Target";
    private static final String EMAIL = "erasure-target@example.test";

    /**
     * A second subject for the cross-organization test, deliberately sharing no substring with {@link #TARGET}: the
     * sweep now matches by substring, and two overlapping ids would let one test's committed leftovers register as the
     * other's hits.
     */
    private static final String CROSS_ORG_SUBJECT = "cross-org-subject";

    @Autowired
    private HubService hubService;

    @Autowired
    private AccountErasure accountErasure;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @MockitoBean
    private OrganizationMembershipSource memberships;

    private ErasureSweepFixtures fixtures;

    @MockitoBean
    private IdentityOrganizations identityOrganizations;

    @MockitoBean
    private IdentityAccounts identityAccounts;

    @BeforeEach
    void fixtures() {
        fixtures = new ErasureSweepFixtures(jdbc);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void afterErasureTheSubjectNameAndEmailSurviveNowhereInTheSchema() {

        // given
        seedFullMember("Sweep Hub", TARGET, NAME, EMAIL);

        // The scim id is its own needle, not just a seeding detail: 'scim-sweep-target' equals none of the subject,
        // name or email, so without it the predicate could never see directory_group_member.user_scim_id - a declared
        // SUBJECT column - go missing even if its DELETE were removed entirely.
        var needles = List.of(TARGET, NAME, EMAIL, ErasureSweepFixtures.scimIdOf(TARGET));

        // Per needle rather than merely non-empty. A single "before is not empty" check stays green when any one
        // seeding INSERT stops running, and the emptiness assertion below then passes vacuously for that table -
        // a guard that cannot fail is not a guard.
        var before = fixtures.hitsFor(needles);
        assertThat(needles).allSatisfy(needle -> assertThat(before)
                .describedAs("the fixture must plant '%s' before erasure can prove anything about it", needle)
                .anyMatch(hit -> hit.endsWith("'" + needle + "'")));

        // when
        accountErasure.erase(TARGET);

        // then
        var hits = fixtures.hitsFor(needles);
        assertThat(hits).describedAs("every trace of an erased member must be gone from every text column").isEmpty();
    }

    /**
     * A subject is the same Keycloak {@code sub} in every hub it belongs to, so an eraser that lost its
     * {@code organization_id = :org} predicate would reach the same person's rows in hubs this erasure was never asked
     * about - and stamp them with this hub's surrogate, tying together traces {@link SurrogateIds} exists to keep
     * unlinkable. RLS protects production from that; this class connects as the Testcontainers superuser precisely so
     * it does not, which makes it the one place a dropped predicate can surface at all.
     */
    @Test
    void erasureInOneHubLeavesTheSameSubjectsRowsInAnotherHubUntouched() {

        // given
        var erasedHub = seedFullMember("Erased Hub", CROSS_ORG_SUBJECT, "Cross Org Subject", "cross-org@example.test");
        var untouchedHub = seedOtherHubNaming(CROSS_ORG_SUBJECT);

        // only the first hub is a membership this erasure is asked about
        when(memberships.membershipsFor(CROSS_ORG_SUBJECT))
                .thenReturn(List.of(new OrganizationMembership(erasedHub, "Erased Hub")));

        // when
        accountErasure.erase(CROSS_ORG_SUBJECT);

        // then
        assertThat(fixtures.contributorsIn(erasedHub))
                .describedAs("the erased hub's rows must no longer name the subject").doesNotContain(CROSS_ORG_SUBJECT);
        assertThat(fixtures.contributorsIn(untouchedHub))
                .describedAs("another hub's rows name the same subject and this erasure was never asked about them")
                .containsOnly(CROSS_ORG_SUBJECT);
    }

    /** Production invite codes are crypto-random base62 and name nobody; the fixture keeps that property. */
    private static String inviteCodeFor(String hubId) {
        return "Kq7Zt2Ra9Wb" + hubId.hashCode();
    }

    /**
     * One member, fully lived-in: a hub owned by someone else (so the SOLE_OWNER guard never fires for the subject
     * under test), one row per module's eraser, and every branch of the events module's time/status/outcome splits.
     * Seeded with direct SQL rather than through every module's own service, the same choice
     * {@code MemberErasureIntegrationTest} makes, because most of these rows (a personal access token, an expertise
     * signal) have no self-serve creation path at all.
     */
    private String seedFullMember(String hubName, String userId, String name, String email) {

        when(identityOrganizations.createFreshHubOrganization(any(), any())).thenReturn("kc-org");
        when(identityOrganizations.ensureHubOrganization(any(), any())).thenReturn("kc-org");

        ErasureSweepFixtures.authenticateAs(OWNER);
        var hub = hubService.create(new CreateHubRequest(hubName, "Sweep fixture", HubVisibility.PUBLIC));
        var hubId = hub.id();

        ErasureSweepFixtures.authenticateAs(userId);
        hubService.join(hubId);
        when(memberships.membershipsFor(userId)).thenReturn(List.of(new OrganizationMembership(hubId, hubName)));

        // Leave an org-scoped token active for the rest of setup and the sweep itself, rather than the org-less one
        // create/join used: with the dev fallback (allow-default-fallback) the org-less token still resolves, but
        // only after logging a warning on every single connection acquisition - noise this loop would multiply once
        // per column per needle.
        ErasureSweepFixtures.authenticateAsInOrg(userId, hubId);

        fixtures.seedOpenRows(hubId, userId, name, email);

        // hub: an invite the target created, still usable after they are gone
        jdbc.update(
                "INSERT INTO community_invite (organization_id, code, created_by, created_at, updated_at, "
                        + "version) VALUES (:org, :code, :user, now(), now(), 0)",
                Map.of("org", hubId, "code", inviteCodeFor(hubId), "user", userId));

        // identity's own person-axis row: the account every sign-in records, whether or not the person belongs to a
        // hub. It carries the subject, the name and the email, so all three needles are planted here too.
        jdbc.update(
                "INSERT INTO platform_account (subject, email, display_name, first_seen_at, last_seen_at) "
                        + "VALUES (:user, :email, :name, now(), now())",
                Map.of("user", userId, "email", email, "name", name));

        jdbc.update("INSERT INTO person_ring (subject, ring, created_at, updated_at) VALUES (:user, 'GOLD', now(), "
                + "now())", Map.of("user", userId));
        // The retired payment rows: the person axis. No organization_id anywhere in these five tables, so they are
        // seeded on the
        // subject alone - and the charge is seeded with the idempotency key production actually builds, which is
        // the subject and the term run together. A subject-only anonymisation leaves that key naming the person,
        // and this sweep is the only layer that looks at a column nobody declared as an identifier.
        jdbc.update(
                "INSERT INTO standing (subject, ring, paid_through, renewing, currency, started_at, created_at, "
                        + "updated_at) VALUES (:user, 'GOLD', DATE '2026-09-17', true, 'EUR', now(), now(), now())",
                Map.of("user", userId));
        jdbc.update("INSERT INTO standing_card (subject, brand, last_four, expiry_month, expiry_year, "
                + "provider_customer_id, created_at, updated_at) VALUES (:user, 'visa', '4242', 12, 2030, "
                + ":customer, now(), now())", Map.of("user", userId, "customer", "ctm-" + userId));
        jdbc.update("INSERT INTO standing_charge (subject, amount_minor, currency, state, idempotency_key, "
                + "provider_transaction_id, term_start, created_at, updated_at) VALUES (:user, 499, 'EUR', 'PAID', "
                + ":key, 'txn-sweep', DATE '2026-09-17', now(), now())",
                Map.of("user", userId, "key", userId + "-2026-09-17"));
        // provider_adjustment_id is deliberately NOT built from userId: it is Paddle's own opaque id, the eraser
        // never touches it, and a needle planted inside a column nobody anonymises would fail this sweep for a
        // reason that has nothing to do with a real erasure bug.
        jdbc.update("INSERT INTO standing_adjustment (provider_adjustment_id, subject, provider_transaction_id, "
                + "action, status, amount_minor, currency, reason, created_at, updated_at) VALUES "
                + "(:adjustmentId, :user, 'txn-sweep', 'refund', 'approved', 499, 'EUR', 'sweep-reason', now(), "
                + "now())", Map.of("adjustmentId", "adj-sweep-" + Math.abs(userId.hashCode()), "user", userId));
        // standing_rate is DELETE_ROW, unlike the other three: the row must be gone outright after erasure, not
        // merely scrubbed of the subject, and a leftover row here would still carry the subject in its own column.
        jdbc.update(
                "INSERT INTO standing_rate (subject, amount_minor, currency, origin, note, created_at, "
                        + "updated_at) VALUES (:user, 199, 'EUR', 'OVERRIDE', 'sweep-note', now(), now())",
                Map.of("user", userId));
        return hubId;
    }

    /**
     * A hub the erased subject is not a member of, holding rows that name the same Keycloak {@code sub}. Nothing in
     * this hub is in scope for their erasure, and an eraser missing its {@code organization_id} predicate is the only
     * thing that could reach it.
     */
    private String seedOtherHubNaming(String userId) {

        ErasureSweepFixtures.authenticateAs(OWNER);
        var hubId = hubService.create(new CreateHubRequest("Untouched Hub", "Sweep fixture", HubVisibility.PUBLIC))
                .id();
        ErasureSweepFixtures.authenticateAsInOrg(OWNER, hubId);

        fixtures.seedArtifactNaming(hubId, userId);
        return hubId;
    }

}
