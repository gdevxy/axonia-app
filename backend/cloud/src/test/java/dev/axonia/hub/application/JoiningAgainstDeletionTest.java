package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import dev.axonia.departure.application.MemberRemovals;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.domain.CommunityInvite;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.application.scim.ScimGroup;
import dev.axonia.identity.application.scim.ScimGroupService;
import dev.axonia.identity.application.scim.ScimPrincipal;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Somebody arrives while an Owner deletes. The identity provider never holds an Organization that is gone here, and
 * nothing of it stays behind.
 */
class JoiningAgainstDeletionTest extends CompanyTestSupport {

    @Autowired
    private CompanyDeletion companyDeletion;

    @Autowired
    private HubProvisioner hubProvisioner;

    @Autowired
    private CompanyJoining companyJoining;

    @Autowired
    private MemberRemovals removals;

    @Autowired
    private ScimGroupService scimGroups;

    @Autowired
    private TransactionTemplate transactions;

    @MockitoSpyBean
    private CommunityInviteStore inviteStore;

    private final List<String> told = new CopyOnWriteArrayList<>();

    @BeforeEach
    void theIdentityProviderKeepsAList() {

        doAnswer(_ -> told.add("add")).when(identityOrganizations).addMember(any(), eq(ALICE));
        doAnswer(_ -> told.add("delete")).when(identityOrganizations).deleteHubOrganization(any());
    }

    @ParameterizedTest
    @EnumSource
    void aDeletionWaitsForAnIdentityStepThatHasBegun(Space space) throws Exception {

        // given
        var id = space.open(this);
        var code = space.link(this, id);
        var deletion = deletionDuringTheIdentityStep(space, id);
        signInTo(null, ALICE);

        // when
        acceptance.accept(code, null);
        deletion.get(60, TimeUnit.SECONDS);

        // then
        assertThat(told).containsExactly("add", "delete");
    }

    @Test
    void aDeletionWaitsForSomebodyBeingLetBackIn() throws Exception {

        // given
        var company = openedCompany();
        profile(company, ALICE);
        removals.remove(ALICE, false);
        var deletion = deletionDuringTheIdentityStep(Space.COMPANY, company);

        // when
        try {
            removals.letBackIn(ALICE);
        } catch (NotFoundException gone) {
            assertThat(gone).hasMessageContaining("not found");
        }
        deletion.get(60, TimeUnit.SECONDS);

        // then
        assertThat(told).startsWith("add").endsWith("delete");
    }

    @Test
    void aDeletionWaitsForARemovalThatHasBegun() throws Exception {

        // given
        var company = openedCompany();
        profile(company, ALICE);
        var deletion = new CompletableFuture<Void>();
        doAnswer(_ -> {
            begin(deletion, () -> Space.COMPANY.delete(this, company));
            return told.add("remove");
        }).when(identityOrganizations).removeMember(company, ALICE);

        // when
        removals.remove(ALICE, false);
        deletion.get(60, TimeUnit.SECONDS);

        // then
        assertThat(told).containsExactly("remove", "delete");
    }

    @ParameterizedTest
    @EnumSource
    void anIdentityStepAfterTheDeletionCreatesNothing(Space space) throws Exception {

        // given
        var id = space.open(this);
        var code = space.link(this, id);
        doAnswer(invocation -> {
            afterCommit(() -> elsewhere(() -> space.delete(this, id)).join());
            return invocation.callRealMethod();
        }).when(inviteStore).consumeUse(any());
        clearInvocations(identityOrganizations);
        signInTo(null, ALICE);

        // when / then
        assertThatThrownBy(() -> acceptance.accept(code, null)).isInstanceOf(NotFoundException.class)
                .hasMessage("Invite not found");
        assertThat(told).containsExactly("delete");
        verify(identityOrganizations, never()).ensureHubOrganization(eq(id), any());
    }

    @ParameterizedTest
    @EnumSource
    void aLinkWhoseOrganizationIsGoneAnswersLikeAnyDeadLink(Space space) throws Exception {

        // given
        var id = space.open(this);
        var invite = inviteStore.findByCode(space.link(this, id)).orElseThrow();
        space.delete(this, id);

        // when / then
        assertThatThrownBy(() -> OrganizationScope.runAs(id, () -> space.join(this, invite)))
                .isInstanceOf(NotFoundException.class).hasMessage("Invite not found");
    }

    @Test
    void aGroupTheDirectoryPushesMeanwhileGoesWithTheCompany() throws Exception {

        // given
        var company = openedCompany();
        var deletion = new CompletableFuture<Void>();

        // when
        OrganizationScope.runAs(company, () -> transactions.executeWithoutResult(_ -> {
            scimGroups.create(new ScimPrincipal(company), ScimGroup.builder().displayName("Engineering").build());
            begin(deletion, () -> Space.COMPANY.delete(this, company));
        }));
        deletion.get(60, TimeUnit.SECONDS);

        // then
        assertThat(countAsOwner("SELECT count(*) FROM directory_group WHERE organization_id = '" + company + "'"))
                .isZero();
    }

    /** Starts it while the identity provider is asked, and gives it time to overtake. */
    private CompletableFuture<Void> deletionDuringTheIdentityStep(Space space, String id) {

        var deletion = new CompletableFuture<Void>();
        doAnswer(_ -> {
            if (told.isEmpty()) {
                begin(deletion, () -> space.delete(this, id));
            }
            return "kc-org";
        }).when(identityOrganizations).ensureHubOrganization(eq(id), any());
        return deletion;
    }

    private static void begin(CompletableFuture<Void> deletion, Runnable action) {

        var running = elsewhere(action);
        running.whenComplete((_, failure) -> settle(deletion, failure));
        giveItTime(running);
    }

    private static void settle(CompletableFuture<Void> deletion, Throwable failure) {

        if (failure == null) {
            deletion.complete(null);
        } else {
            deletion.completeExceptionally(failure);
        }
    }

    private static void giveItTime(CompletableFuture<Void> running) {

        running.copy().completeOnTimeout(null, 2, TimeUnit.SECONDS).join();
    }

    private static CompletableFuture<Void> elsewhere(Runnable action) {

        return CompletableFuture.runAsync(() -> {
            try {
                action.run();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    private static void afterCommit(Runnable action) {

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }

    enum Space {
        COMMUNITY {
            @Override
            String open(JoiningAgainstDeletionTest test) throws SQLException {
                return test.hub(HubVisibility.PRIVATE);
            }

            @Override
            String link(JoiningAgainstDeletionTest test, String id) {
                signInTo(id, OLIVIA);
                return test.inviteService.create(id, new CreateInviteRequest(null, null)).code();
            }

            @Override
            void delete(JoiningAgainstDeletionTest test, String id) {
                signInTo(id, OLIVIA);
                test.hubService.delete(id);
            }

            @Override
            Object join(JoiningAgainstDeletionTest test, CommunityInvite invite) {
                return test.hubProvisioner.acceptInvite(invite.id(), invite.organizationId(), ALICE, "Alice");
            }
        },
        COMPANY {
            @Override
            String open(JoiningAgainstDeletionTest test) throws SQLException {
                return test.openedCompany();
            }

            @Override
            String link(JoiningAgainstDeletionTest test, String id) {
                return test.invites.linkOrNew().code();
            }

            @Override
            void delete(JoiningAgainstDeletionTest test, String id) {
                signInTo(id, OLIVIA);
                test.companyDeletion.delete(id, "Northwind");
            }

            @Override
            Object join(JoiningAgainstDeletionTest test, CommunityInvite invite) {
                return test.companyJoining.join(invite, ALICE, null);
            }
        };

        abstract String open(JoiningAgainstDeletionTest test) throws SQLException;

        abstract String link(JoiningAgainstDeletionTest test, String id);

        abstract void delete(JoiningAgainstDeletionTest test, String id);

        abstract Object join(JoiningAgainstDeletionTest test, CommunityInvite invite);
    }
}
