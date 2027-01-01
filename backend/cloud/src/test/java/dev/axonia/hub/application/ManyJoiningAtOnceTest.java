package dev.axonia.hub.application;

import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.zaxxer.hikari.HikariDataSource;

import dev.axonia.departure.application.IdentityCatchUpSweep;
import dev.axonia.departure.application.MemberRemovals;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.shared.api.security.CurrentToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Many people follow one link while the identity provider is slow to answer. */
@TestPropertySource(properties = "axonia.identity.membership-steps.wait=2s")
class ManyJoiningAtOnceTest extends CompanyTestSupport {

    private static final int STEPS_AT_ONCE = 4;
    private static final int COLLEAGUES = 8;
    private static final String COLLEAGUE = "colleague-";
    private static final Duration PROMPTLY = Duration.ofSeconds(10);

    @Autowired
    private HikariDataSource hikariDataSource;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MemberRemovals removals;

    @Autowired
    private IdentityCatchUpSweep sweep;

    private final Semaphore asked = new Semaphore(0);
    private final CountDownLatch answers = new CountDownLatch(1);

    private ExecutorService people;

    @BeforeEach
    void peopleArrive() {
        CurrentToken.setAllowDefaultFallback(false);
        people = Executors.newFixedThreadPool(COLLEAGUES);
    }

    @AfterEach
    void peopleGo() {
        answers.countDown();
        people.close();
        CurrentToken.setAllowDefaultFallback(true);
    }

    @Test
    void oneSlowAnswerHoldsUpNobodyElse() throws Exception {

        // given
        var elsewhere = openedCompany();
        openedCompany();
        var code = invites.linkOrNew().code();
        doAnswer(_ -> slowAnswer()).when(identityOrganizations).addMember(any(), eq(ALICE));
        var alice = accept(ALICE, code);
        assertThat(asked.tryAcquire(10, TimeUnit.SECONDS)).isTrue();

        // when
        var bob = accept(BOB, code);
        var unrelated = linkOf(elsewhere);

        // then
        assertThat(bob).succeedsWithin(PROMPTLY);
        assertThat(unrelated).succeedsWithin(PROMPTLY);
        assertThat(alice).isNotDone();
        answers.countDown();
        assertThat(alice).succeedsWithin(PROMPTLY);
    }

    @Test
    void onePersonAcceptingManyTimesLeavesPlacesForOthers() throws Exception {

        // given
        openedCompany();
        var code = invites.linkOrNew().code();
        doAnswer(_ -> slowAnswer()).when(identityOrganizations).addMember(any(), eq(ALICE));
        var alice = IntStream.range(0, STEPS_AT_ONCE + 1).mapToObj(_ -> accept(ALICE, code)).toList();
        assertThat(asked.tryAcquire(10, TimeUnit.SECONDS)).isTrue();
        Awaitility.await().atMost(PROMPTLY).until(() -> alice.stream().anyMatch(CompletableFuture::isDone));

        // when
        var bob = accept(BOB, code);

        // then
        assertThat(bob).succeedsWithin(PROMPTLY);
        answers.countDown();
    }

    @Test
    void aRemovalStillUnderWayAtTheIdentityProviderHoldsUpNoJoin() throws Exception {

        // given
        var company = openedCompany();
        profile(company, ALICE);
        var code = invites.linkOrNew().code();
        doAnswer(_ -> slowAnswer()).when(identityOrganizations).removeMember(company, ALICE);
        var removal = as(company, OLIVIA, () -> removals.remove(ALICE, false));
        assertThat(asked.tryAcquire(10, TimeUnit.SECONDS)).isTrue();

        // when
        var bob = accept(BOB, code);

        // then
        assertThat(bob).succeedsWithin(PROMPTLY);
        answers.countDown();
        assertThat(removal).succeedsWithin(PROMPTLY);
    }

    @Test
    void moreJoinsThanStepsAtOnceLeaveConnectionsFree() throws Exception {

        // given
        var elsewhere = openedCompany();
        var company = openedCompany();
        var code = invites.linkOrNew().code();
        doAnswer(_ -> slowAnswer()).when(identityOrganizations).addMember(any(), startsWith(COLLEAGUE));

        // when
        var joins = IntStream.range(0, COLLEAGUES).mapToObj(number -> accept(COLLEAGUE + number, code)).toList();

        // then
        assertThat(asked.tryAcquire(STEPS_AT_ONCE, 10, TimeUnit.SECONDS)).isTrue();
        Awaitility.await().atMost(PROMPTLY).untilAsserted(() -> assertThat(joined(company)).isEqualTo(COLLEAGUES));
        assertThat(linkOf(elsewhere)).succeedsWithin(PROMPTLY);
        Awaitility.await().atMost(PROMPTLY).untilAsserted(
                () -> assertThat(joins.stream().filter(CompletableFuture::isDone)).hasSize(COLLEAGUES - STEPS_AT_ONCE));
        assertThat(asked.availablePermits()).isZero();
        assertThat(hikariDataSource.getHikariPoolMXBean().getActiveConnections()).isEqualTo(STEPS_AT_ONCE);
    }

    @Test
    void whoeverFoundNoPlaceIsJoinedAndIsAddedByTheSweep() throws Exception {

        // given
        var code = linkWhileEveryStepIsTaken();

        // when
        mvc.perform(post("/axonia/invites/" + code + "/accept").with(jwt().jwt(token -> token.subject(ALICE))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("identity_provider_busy")).andExpect(jsonPath("$.detail")
                        .value("This membership is saved, but signing in is not ready yet. Try again in a moment."));
        verify(identityOrganizations, never()).addMember(any(), eq(ALICE));
        answers.countDown();
        sweep.tick();

        // then
        verify(identityOrganizations).addMember("kc-org", ALICE);
        clearInvocations(identityOrganizations);
        sweep.tick();
        verify(identityOrganizations, never()).addMember(any(), any());
    }

    @Test
    void whoeverFoundNoPlaceGetsInByAcceptingAgain() throws Exception {

        // given
        var code = linkWhileEveryStepIsTaken();
        assertThat(accept(ALICE, code)).failsWithin(PROMPTLY);
        answers.countDown();

        // when
        mvc.perform(post("/axonia/invites/" + code + "/accept").with(jwt().jwt(token -> token.subject(ALICE))))
                .andExpect(status().isOk());

        // then
        verify(identityOrganizations, atLeastOnce()).addMember("kc-org", ALICE);
    }

    @Test
    void aLinkForOnePersonStillLetsThemInAfterTheyFoundNoPlace() throws Exception {

        // given
        var hub = hub(HubVisibility.PRIVATE);
        signInTo(hub, OLIVIA);
        var code = inviteService.create(hub, new CreateInviteRequest(null, 1)).code();
        linkWhileEveryStepIsTaken();
        mvc.perform(post("/axonia/invites/" + code + "/accept").with(jwt().jwt(token -> token.subject(ALICE))))
                .andExpect(status().isServiceUnavailable());
        answers.countDown();

        // when
        mvc.perform(post("/axonia/invites/" + code + "/accept").with(jwt().jwt(token -> token.subject(ALICE))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_MEMBER"));

        // then
        verify(identityOrganizations).addMember("kc-org", ALICE);
        assertThat(joined(hub)).isOne();
    }

    @Test
    void somebodyRemovedWhileBeingAddedIsRemovedAfterwards() throws Exception {

        // given
        var hub = hub(HubVisibility.PRIVATE);
        signInTo(hub, OLIVIA);
        var code = inviteService.create(hub, new CreateInviteRequest(null, null)).code();
        var told = new ArrayList<String>();
        doAnswer(_ -> {
            slowAnswer();
            return told.add("add");
        }).when(identityOrganizations).addMember(any(), eq(ALICE));
        doAnswer(_ -> told.add("remove")).when(identityOrganizations).removeMember(hub, ALICE);
        var join = accept(ALICE, code);
        assertThat(asked.tryAcquire(10, TimeUnit.SECONDS)).isTrue();

        // when
        var removal = as(hub, OLIVIA, () -> removals.remove(ALICE, false));
        Awaitility.await().atMost(PROMPTLY).until(() -> departures(hub, ALICE, "REMOVED") == 1);
        assertThat(removal.copy().completeOnTimeout(null, 2, TimeUnit.SECONDS)).succeedsWithin(PROMPTLY);
        answers.countDown();

        // then
        assertThat(join).succeedsWithin(PROMPTLY);
        assertThat(removal).succeedsWithin(PROMPTLY);
        assertThat(told).containsExactly("add", "remove");
    }

    private String linkWhileEveryStepIsTaken() throws SQLException, InterruptedException {

        openedCompany();
        var code = invites.linkOrNew().code();
        doAnswer(_ -> slowAnswer()).when(identityOrganizations).addMember(any(), startsWith(COLLEAGUE));
        IntStream.range(0, STEPS_AT_ONCE).forEach(number -> accept(COLLEAGUE + number, code));
        assertThat(asked.tryAcquire(STEPS_AT_ONCE, 10, TimeUnit.SECONDS)).isTrue();
        return code;
    }

    private Object slowAnswer() throws InterruptedException {

        asked.release();
        assertThat(answers.await(60, TimeUnit.SECONDS)).isTrue();
        return null;
    }

    private CompletableFuture<Void> accept(String subject, String code) {
        return as(null, subject, () -> acceptance.accept(code, null));
    }

    private CompletableFuture<Void> linkOf(String company) {
        return as(company, OLIVIA, invites::linkOrNew);
    }

    private CompletableFuture<Void> as(String organizationId, String subject, Runnable action) {

        return CompletableFuture.runAsync(() -> {
            signInTo(organizationId, subject);
            try {
                action.run();
            } finally {
                SecurityContextHolder.clearContext();
            }
        }, people);
    }

    private static long joined(String company) throws SQLException {
        return countAsOwner("SELECT sum(use_count) FROM community_invite WHERE organization_id = '" + company + "'");
    }
}
