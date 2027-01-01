package dev.axonia.departure.application;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.privacy.application.AccountErasure;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** More memberships end or start again at the same moment than the pool has connections. */
@TestPropertySource(properties = {"axonia.identity.membership-steps.at-once=2",
        "spring.datasource.hikari.maximum-pool-size=5"})
class ManyLeavingAtOnceTest extends DirectoryTestSupport {

    private static final int STEPS_AT_ONCE = 2;
    private static final int POOL = 5;
    private static final String COLLEAGUE = "leaving-";
    private static final List<String> COLLEAGUES = IntStream.range(0, 2 * POOL).mapToObj(number -> COLLEAGUE + number)
            .toList();
    private static final Duration PROMPTLY = Duration.ofSeconds(15);

    @Autowired
    private IdentityCatchUpSweep sweep;

    @Autowired
    private AccountErasure accountErasure;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private TransactionTemplate transactions;

    private final Semaphore asked = new Semaphore(0);
    private final CountDownLatch answers = new CountDownLatch(1);

    private ExecutorService requests;

    @BeforeEach
    void requestsArrive() {
        requests = Executors.newFixedThreadPool(COLLEAGUES.size() + 1);
    }

    @AfterEach
    void requestsEnd() {
        answers.countDown();
        requests.close();
    }

    @Test
    void removalsLeaveConnectionsFree() throws Exception {

        // given
        for (var subject : COLLEAGUES) {
            member(company, subject);
        }
        doAnswer(_ -> slowAnswer()).when(identityOrganizations).removeMember(eq(company), startsWith(COLLEAGUE));

        // when
        var removed = forEverybody(subject -> {
            signInTo(company, OLIVIA);
            removals.remove(subject, false);
        });

        // then
        assertOnlyTheStepsAreStillUnderWay(removed);
        sweep.tick();
        assertThat(outdated()).isZero();
        for (var subject : COLLEAGUES) {
            verify(identityOrganizations, atLeastOnce()).removeMember(company, subject);
        }
    }

    @Test
    void aDirectorySwitchingEverybodyOffLeavesConnectionsFree() throws Exception {

        // given
        theDirectoryManagesEverybody();
        doAnswer(_ -> slowAnswer()).when(identityOrganizations).removeMember(eq(company), startsWith(COLLEAGUE));

        // when
        var switchedOff = forEverybody(subject -> decide(subject, false));

        // then
        assertOnlyTheStepsAreStillUnderWay(switchedOff);
        sweep.tick();
        assertThat(outdated()).isZero();
        for (var subject : COLLEAGUES) {
            verify(identityOrganizations, atLeastOnce()).removeMember(company, subject);
        }
    }

    @Test
    void aDirectorySwitchingEverybodyOnLeavesConnectionsFree() throws Exception {

        // given
        theDirectoryManagesEverybody();
        COLLEAGUES.forEach(subject -> decide(subject, false));
        doAnswer(_ -> slowAnswer()).when(identityOrganizations).addMember(any(), startsWith(COLLEAGUE));

        // when
        var switchedOn = forEverybody(subject -> decide(subject, true));

        // then
        assertOnlyTheStepsAreStillUnderWay(switchedOn);
        sweep.tick();
        assertThat(outdated()).isZero();
        for (var subject : COLLEAGUES) {
            verify(identityOrganizations, atLeastOnce()).addMember("kc-org", subject);
        }
    }

    @Test
    void erasuresLeaveConnectionsFreeAndEachDeletesItsAccount() throws Exception {

        // given
        var hub = hub(HubVisibility.PRIVATE);
        for (var subject : COLLEAGUES) {
            member(hub, subject);
            when(membershipSource.membershipsFor(subject)).thenReturn(List.of(new OrganizationMembership(hub)));
        }
        doAnswer(_ -> slowAnswer()).when(identityOrganizations).removeMember(eq(hub), startsWith(COLLEAGUE));

        // when
        var erased = forEverybody(accountErasure::erase);

        // then
        assertOnlyTheStepsAreStillUnderWay(erased);
        for (var subject : COLLEAGUES) {
            verify(identityAccounts).deleteAccount(subject);
        }
    }

    @Test
    void everyConnectionMayHaveAChangeToPassOn() {

        // given
        var allCommitTogether = new CyclicBarrier(POOL);

        // when
        var changes = COLLEAGUES.stream().limit(POOL).map(
                subject -> request(() -> OrganizationScope.runAs(company, () -> transactions.executeWithoutResult(_ -> {
                    jdbc.queryForList("SELECT 1", Map.of());
                    events.publishEvent(new IdentityMembershipOutdated(company, subject));
                    await(allCommitTogether);
                })))).toList();

        // then
        assertThat(changes).allSatisfy(change -> assertThat(change).succeedsWithin(PROMPTLY));
    }

    private void theDirectoryManagesEverybody() throws SQLException {

        for (var subject : COLLEAGUES) {
            member(company, subject);
            managed(subject);
        }
    }

    private void decide(String subject, boolean active) {

        try {
            assertThat(switched(subject, active)).hasStatus(200);
        } catch (SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private List<CompletableFuture<Void>> forEverybody(Consumer<String> action) {
        return COLLEAGUES.stream().map(subject -> request(() -> action.accept(subject))).toList();
    }

    private void assertOnlyTheStepsAreStillUnderWay(List<CompletableFuture<Void>> running) throws Exception {

        assertThat(asked.tryAcquire(STEPS_AT_ONCE, 15, TimeUnit.SECONDS)).isTrue();
        Awaitility.await().atMost(PROMPTLY)
                .untilAsserted(() -> assertThat(running.stream().filter(CompletableFuture::isDone))
                        .hasSize(COLLEAGUES.size() - STEPS_AT_ONCE));
        assertThat(request(() -> assertThat(me(ALICE)).hasStatus(200))).succeedsWithin(PROMPTLY);
        answers.countDown();
        assertThat(running).allSatisfy(one -> assertThat(one).succeedsWithin(PROMPTLY));
    }

    private Object slowAnswer() throws InterruptedException {

        asked.release();
        assertThat(answers.await(60, TimeUnit.SECONDS)).isTrue();
        return null;
    }

    private CompletableFuture<Void> request(Runnable action) {

        return CompletableFuture.runAsync(() -> {
            try {
                action.run();
            } finally {
                SecurityContextHolder.clearContext();
            }
        }, requests);
    }

    private static void await(CyclicBarrier barrier) {

        try {
            barrier.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException | BrokenBarrierException | TimeoutException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private long outdated() throws SQLException {

        return countAsOwner("SELECT (SELECT count(*) FROM organization_return WHERE organization_id = '%1$s') + "
                .formatted(company)
                + "(SELECT count(*) FROM organization_departure WHERE organization_id = '%s' AND identity_pending)"
                        .formatted(company));
    }
}
