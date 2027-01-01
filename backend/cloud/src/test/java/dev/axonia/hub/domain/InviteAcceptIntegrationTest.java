package dev.axonia.hub.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import dev.axonia.hub.adapter.out.persistence.CommunityInviteEntity;
import dev.axonia.hub.adapter.out.persistence.CommunityInviteRepository;
import dev.axonia.hub.application.HubProvisioner;
import dev.axonia.hub.application.ProvisionHubRequest;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Three properties the design spec promises that no unit test can prove, because {@code HubProvisionerTest} mocks
 * {@link CommunityInviteRepository} and therefore can only assert what the mock was told to return, never what the real
 * transaction actually does to the row:
 *
 * <ul>
 * <li>{@code alreadyMember_consumesNoUse} - a member is answered ALREADY_MEMBER and the link keeps its use.
 * <li>{@code joinWithoutAUseLeft_isRolledBack} - whoever finds the last use taken does not stay joined.
 * <li>{@code concurrentLastUse_exactlyOneWins} — two callers racing for the last use resolve in the database, not in
 * application code: exactly one {@code consumeUse} call returns 1.
 * </ul>
 *
 * Both invoke {@link HubProvisioner} through the autowired Spring bean (never {@code new HubProvisioner(...)}) so the
 * {@code @Transactional} proxy is actually in play, and both read the invite row back independently (fresh JDBC reads)
 * rather than trusting a stale in-memory entity.
 */
@SpringBootTest
@ActiveProfiles("DEV")
class InviteAcceptIntegrationTest {

    private static final String OWNER_LABEL = "Owner";

    @Autowired
    private HubProvisioner provisioner;

    @Autowired
    private CommunityInviteRepository inviteRepository;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void nonMember_acceptInvite_incrementsUseCountToOne() {
        // given — a fresh invite, no expiry, no max uses, on a hub the accepting subject has never joined. This
        // proves the fixture CAN succeed, so the rollback assertion below is not vacuously true.
        var slug = "invite-accept-success";
        var owner = "owner-" + slug;
        provisionHub(slug, owner);
        var inviteId = seedInvite(slug, owner, null);

        // when — a genuinely new subject accepts through the real Spring bean
        OrganizationScope.runAs(slug, () -> provisioner.acceptInvite(inviteId, slug, "joiner-" + slug, "Joiner"));

        // then — the use was durably recorded; read back independently of the entity returned above
        assertThat(currentUseCount(slug, inviteId)).isEqualTo(1);
    }

    @Test
    void alreadyMember_consumesNoUse() {
        // given - the invite's creator is already a member: the hub's access seeding bound them to the Owner role
        // during
        // provisioning, before any invite exists
        var slug = "invite-accept-already-member";
        var owner = "owner-" + slug;
        provisionHub(slug, owner);
        var inviteId = seedInvite(slug, owner, null);

        // when — the already-a-member owner "accepts" their own hub's invite through the real bean, so the
        // @Transactional proxy around HubProvisioner#acceptInvite is genuinely in play
        assertThatThrownBy(
                () -> OrganizationScope.runAs(slug, () -> provisioner.acceptInvite(inviteId, slug, owner, OWNER_LABEL)))
                .isInstanceOf(ConflictException.class).extracting("code").isEqualTo("ALREADY_MEMBER");

        // then
        assertThat(currentUseCount(slug, inviteId)).isZero();
    }

    @Test
    void joinWithoutAUseLeft_isRolledBack() {
        // given
        var slug = "invite-accept-used-up";
        var owner = "owner-" + slug;
        provisionHub(slug, owner);
        var inviteId = seedInvite(slug, owner, 1);
        OrganizationScope.runAs(slug, () -> provisioner.acceptInvite(inviteId, slug, "first-" + slug, "First"));

        // when
        assertThatThrownBy(() -> OrganizationScope.runAs(slug,
                () -> provisioner.acceptInvite(inviteId, slug, "second-" + slug, "Second")))
                .isInstanceOf(NotFoundException.class);

        // then
        assertThat(currentUseCount(slug, inviteId)).isEqualTo(1);
        assertThat(OrganizationScope.runAs(slug,
                () -> jdbc.queryForObject(
                        "SELECT (SELECT count(*) FROM memberships WHERE user_id = :subject) + "
                                + "(SELECT count(*) FROM role_binding WHERE subject_id = :subject)",
                        Map.of("subject", "second-" + slug), Long.class)))
                .isZero();
    }

    /**
     * Fires N concurrent {@code consumeUse} calls, each on its own thread with its own transaction/connection (Spring
     * Data JDBC wraps each repository call in its own transaction when none is already open), racing for the invite's
     * single remaining use. If {@code consumeUse}'s SQL WHERE clause ever dropped its re-check of {@code max_uses}, two
     * or more callers could both read {@code use_count = 0} under READ COMMITTED and both succeed; this test would then
     * fail because more than one result would be 1, or the final count would exceed 1.
     */
    @Test
    void concurrentLastUse_exactlyOneWins() throws Exception {
        // given — exactly one use left
        var slug = "invite-accept-race";
        var owner = "owner-" + slug;
        provisionHub(slug, owner);
        var inviteId = seedInvite(slug, owner, 1);

        var threadCount = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        var ready = new CountDownLatch(threadCount);
        var go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        try {
            for (var i = 0; i < threadCount; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    if (!go.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Never released from the start latch");
                    }
                    return OrganizationScope.runAs(slug, () -> inviteRepository.consumeUse(inviteId));
                }));
            }
            // when — every thread is parked on the same latch, then released at once so the consumeUse calls
            // genuinely overlap rather than running one after another
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();

            var results = new ArrayList<Integer>();
            for (var future : futures) {
                results.add(future.get(10, TimeUnit.SECONDS));
            }

            // then — the row-locking WHERE clause inside consumeUse's UPDATE is where the race actually resolves:
            // exactly one racer sees 1, the rest see 0
            assertThat(results).filteredOn(result -> result == 1).hasSize(1);
            assertThat(results).filteredOn(result -> result == 0).hasSize(threadCount - 1);
            assertThat(currentUseCount(slug, inviteId)).isEqualTo(1);
        } finally {
            pool.shutdown();
            // the worker threads carry a SecurityContextHolder thread-local set by runAs; do not let them outlive us
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private void provisionHub(String slug, String creatorSubject) {
        OrganizationScope.runAs(slug, () -> {
            provisioner.provisionHub(ProvisionHubRequest.builder().organizationId(slug).name("Invite Accept Fixture")
                    .visibility(HubVisibility.PRIVATE).tagline("Invite accept integration fixture").publicAddress(null)
                    .creatorSubject(creatorSubject).creatorLabel(OWNER_LABEL).build());
            return null;
        });
    }

    private Long seedInvite(String slug, String createdBy, Integer maxUses) {
        return OrganizationScope
                .runAs(slug,
                        () -> inviteRepository.save(CommunityInviteEntity.builder().organizationId(slug)
                                .code(InviteCodes.next()).createdBy(createdBy).maxUses(maxUses).useCount(0).build())
                                .getId());
    }

    private int currentUseCount(String slug, Long inviteId) {
        return OrganizationScope.runAs(slug,
                () -> jdbc.queryForObject("SELECT use_count FROM community_invite WHERE id = :id",
                        Map.of("id", inviteId), Integer.class));
    }
}
