package dev.axonia.privacy.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.access.api.AccessSeeding;
import dev.axonia.access.api.FormerOwner;
import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.access.api.OwnerStandDown;
import dev.axonia.community.api.Communities;
import dev.axonia.identity.api.spi.IdentityAccounts;
import dev.axonia.identity.api.spi.OrganizationMembershipSource;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.privacy.api.spi.MemberDataRightsPolicy;
import dev.axonia.privacy.application.ErasureBlocker.BlockerKind;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.PersonDataEraser;
import dev.axonia.shared.api.personaldata.PersonErasure;
import dev.axonia.shared.api.tenancy.SubjectAuthentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class AccountErasureTest {

    private static final String SUBJECT = "user-1";
    private static final Instant NOW = Instant.parse("2026-07-28T00:00:00Z");

    private final OrganizationMembershipSource memberships = mock(OrganizationMembershipSource.class);
    private final OrganizationRegistry organizations = mock(OrganizationRegistry.class);
    private final OrganizationOwners roleBindings = mock(OrganizationOwners.class);
    private final OwnerStandDown owners = mock(OwnerStandDown.class);
    private final AccessSeeding access = mock(AccessSeeding.class);
    private final Communities communities = mock(Communities.class);
    private final MemberPurge purge = mock(MemberPurge.class);
    private final IdentityAccounts identityAccounts = mock(IdentityAccounts.class);
    private final RecordingPersonDataEraser personEraser = new RecordingPersonDataEraser();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private final StubbedPersonRights rights = new StubbedPersonRights();
    private final List<String> pastMemberships = new ArrayList<>();
    private final MemberDataRightsPolicy policy = mock(MemberDataRightsPolicy.class);

    private final AccountErasure accountErasure = new AccountErasure(memberships, organizations,
            new MemberDataRights(List.of(policy)), roleBindings, owners, access, communities, purge, identityAccounts,
            new PersonPurge(List.of(personEraser)), List.of(subject -> pastMemberships), clock);

    @BeforeEach
    void thePolicyAnswers() {

        when(policy.rightsOf(SUBJECT)).thenReturn(Optional.of(rights));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aVouchingCompanyRefusesAndIsNamed() {

        givenMemberships(hub("acme-hub"), enterprise("bigcorp"));

        var preflight = accountErasure.preflight(SUBJECT);

        assertThat(preflight.permitted()).isFalse();
        assertThat(preflight.blockers()).singleElement().satisfies(b -> {
            assertThat(b.kind()).isEqualTo(BlockerKind.ENTERPRISE_MEMBERSHIP);
            assertThat(b.organizationId()).isEqualTo("bigcorp");
            assertThat(b.organizationName()).isEqualTo("Name of bigcorp");
            assertThat(b.communityName()).isNull();
        });
    }

    @Test
    void afterThatMembershipEndsErasingWorks() {

        givenMemberships(hub("acme-hub"), enterprise("bigcorp"));
        pastMemberships.add("bigcorp");

        accountErasure.erase(SUBJECT);

        verify(purge).eraseFrom("acme-hub", SUBJECT, NOW);
        verifyNoMoreInteractions(purge);
        verify(identityAccounts).deleteAccount(SUBJECT);
    }

    /** The identity provider still lists it, and the Organization keeps the rows. */
    @Test
    void anEndedMembershipNeverBlocksAndItsRowsStay() {

        givenMemberships(hub("acme-hub"), enterprise("bigcorp"));
        rights.ended.add("bigcorp");

        assertThat(accountErasure.preflight(SUBJECT).permitted()).isTrue();
        accountErasure.erase(SUBJECT);

        verify(purge).eraseFrom("acme-hub", SUBJECT, NOW);
        verifyNoMoreInteractions(purge);
        verify(identityAccounts).deleteAccount(SUBJECT);
    }

    @Test
    void theLastOwnerOfACompanyIsToldTheCompanyAndNoCommunity() {

        givenMemberships(hub("northwind"));
        when(roleBindings.isLastOwner("northwind", SUBJECT)).thenReturn(true);

        assertThat(accountErasure.preflight(SUBJECT).blockers())
                .containsExactly(new ErasureBlocker(BlockerKind.SOLE_OWNER, "northwind", "Name of northwind", null));
    }

    @Test
    void theLastOwnerOfAHubWithoutItsCommunityIsToldTheHubsName() {

        givenMemberships(hub("acme-hub"));
        when(roleBindings.isLastOwner("acme-hub", SUBJECT)).thenReturn(true);
        when(communities.countFixedAtFounding("acme-hub")).thenReturn(true);
        when(communities.hubCommunityName("acme-hub")).thenReturn(Optional.empty());

        assertThat(accountErasure.preflight(SUBJECT).blockers()).singleElement()
                .extracting(ErasureBlocker::communityName).isEqualTo("Name of acme-hub");
    }

    @Test
    void nothingIsErasedWhenOneMembershipRefuses() {

        givenMemberships(hub("acme-hub"), hub("other-hub"), enterprise("bigcorp"));

        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("Name of bigcorp");

        verifyNoInteractions(owners, purge, identityAccounts);
        assertThat(personEraser.calls).isZero();
    }

    @Test
    void nothingIsErasedWhenACurrentOrganizationCannotBeDecided() {

        givenMemberships(hub("acme-hub"), enterprise("bigcorp"));
        rights.unreadable.add("bigcorp");

        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(owners, purge, identityAccounts);
        assertThat(personEraser.calls).isZero();
    }

    @Test
    void nothingIsErasedWhenAnOrganizationLeftBeforeCannotBeDecided() {

        givenMemberships(hub("acme-hub"));
        pastMemberships.add("bigcorp");
        rights.unreadable.add("bigcorp");

        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(owners, purge, identityAccounts);
        assertThat(personEraser.calls).isZero();
    }

    /** An answer that changes between two reads would delete the account and leave an Organization's rows behind. */
    @Test
    void eachOrganizationIsAskedOncePerErasure() {

        givenMemberships(hub("acme-hub"));

        accountErasure.erase(SUBJECT);

        verify(policy).rightsOf(SUBJECT);
        assertThat(rights.asked).containsExactly("acme-hub");
    }

    @Test
    void preflightIgnoresAMembershipTheLocalRegistryHasNoRowFor() {

        // given - the identity provider still lists a membership (e.g. a hub deleted locally but not yet cleaned up
        // there)
        var ghostId = "ghost-hub";
        when(organizations.organization(ghostId)).thenReturn(Optional.empty());
        givenMemberships(new OrganizationMembership(ghostId, ghostId));

        var preflight = accountErasure.preflight(SUBJECT);

        assertThat(preflight.permitted()).isTrue();
        assertThat(preflight.blockers()).isEmpty();
    }

    @Test
    void refusesTheSoleOwnerOfAHubAndNamesTheCommunityTheyMustDeleteFirst() {

        givenMemberships(hub("acme-hub"));
        givenSoleOwnerOf("acme-hub", "Rust Practitioners");

        var preflight = accountErasure.preflight(SUBJECT);

        assertThat(preflight.permitted()).isFalse();
        assertThat(preflight.blockers()).singleElement().satisfies(b -> {
            assertThat(b.kind()).isEqualTo(BlockerKind.SOLE_OWNER);
            assertThat(b.organizationName()).isEqualTo("Name of acme-hub");
            assertThat(b.communityName()).isEqualTo("Rust Practitioners");
        });
    }

    @Test
    void permitsAPlainMemberOfHubsOnly() {

        givenMemberships(hub("acme-hub"), hub("other-hub"));

        assertThat(accountErasure.preflight(SUBJECT).permitted()).isTrue();
    }

    @Test
    void erasingAlsoReachesAHubLeftBefore() {

        // given
        givenMemberships(hub("acme-hub"));
        rights.exercised.add("left-hub");
        pastMemberships.addAll(List.of("left-hub", "acme-hub"));

        // when
        accountErasure.erase(SUBJECT);

        // then
        verify(purge).eraseFrom("acme-hub", SUBJECT, NOW);
        verify(purge).eraseFrom("left-hub", SUBJECT, NOW);
    }

    @Test
    void aPastMembershipNeverRefusesAnErasure() {

        // given
        givenMemberships();
        pastMemberships.add("bigcorp");

        // when
        accountErasure.erase(SUBJECT);

        // then
        verifyNoInteractions(purge);
        verify(identityAccounts).deleteAccount(SUBJECT);
    }

    @Test
    void eraseRefusesWhenAGuardStillBites() {

        givenMemberships(enterprise("bigcorp"));

        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(ConflictException.class);

        // a refused erasure must destroy nothing - not one hub purged, not one person-rooted row, not the
        // identity-provider account
        verifyNoInteractions(purge, identityAccounts);
        assertThat(personEraser.calls).isZero();
    }

    /**
     * The refusal message reaches a log or a 409 error body verbatim. It still names the blocker's enum constant and
     * raw organization id - it is not user-facing copy - but it must not be {@code ErasureBlocker}'s record
     * {@code toString()}, which would leak a Java type name and field syntax on top of that, e.g.
     * {@code [ErasureBlocker[kind=ENTERPRISE_MEMBERSHIP, organizationId=bigcorp, ...]]}.
     */
    @Test
    void eraseMessageDescribesBlockersInsteadOfDumpingTheRecord() {

        givenMemberships(enterprise("bigcorp"));

        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("ENTERPRISE_MEMBERSHIP").hasMessageContaining("bigcorp")
                .hasMessageNotContaining("ErasureBlocker[");
    }

    /**
     * Same fix, exercised on the other blocker kind so both names (the community's and the Organization's) run under
     * {@code erase}, not only under {@code preflight}.
     */
    @Test
    void eraseMessageNamesTheCommunityForASoleOwnerBlocker() {

        givenMemberships(hub("acme-hub"));
        givenSoleOwnerOf("acme-hub", "Rust Practitioners");

        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("SOLE_OWNER").hasMessageContaining("acme-hub")
                .hasMessageContaining("Rust Practitioners").hasMessageNotContaining("ErasureBlocker[");
    }

    @Test
    void eraseWrapsAnIdentityProviderFailureNamingBothHalves() {

        givenMemberships(hub("acme-hub"), hub("other-hub"));
        doThrow(new RuntimeException("idp down")).when(identityAccounts).deleteAccount(SUBJECT);

        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(AccountErasureIncompleteException.class)
                .hasMessageContaining(SUBJECT).hasMessageContaining("2 Organization")
                .hasCauseInstanceOf(RuntimeException.class);

        // the database half already committed for both hubs before the identity-provider call ran
        verify(purge).eraseFrom("acme-hub", SUBJECT, NOW);
        verify(purge).eraseFrom("other-hub", SUBJECT, NOW);
    }

    /**
     * The mapped 502 tells the caller their data is gone and only sign-out remains, but nobody but the caller can act
     * on that. This is the only record an operator has that an identity provider account was orphaned - it must survive
     * even though {@code @ExceptionHandler}-resolved exceptions are only traced at DEBUG by Spring's own resolver.
     */
    @Test
    void eraseLogsTheIdentityProviderFailureWithItsCauseBeforeWrapping(CapturedOutput output) {

        givenMemberships(hub("acme-hub"), hub("other-hub"));
        var identityProviderFailure = new RuntimeException("idp down");
        doThrow(identityProviderFailure).when(identityAccounts).deleteAccount(SUBJECT);

        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(AccountErasureIncompleteException.class);

        assertThat(output.getOut()).contains(SUBJECT).contains("2 Organization").contains("idp down");
    }

    @Test
    void eraseRunsEveryHubThenDeletesTheIdentityProviderAccountLast() {

        givenMemberships(hub("acme-hub"), hub("other-hub"));

        accountErasure.erase(SUBJECT);

        verify(purge).eraseFrom("acme-hub", SUBJECT, NOW);
        verify(purge).eraseFrom("other-hub", SUBJECT, NOW);
        var order = inOrder(purge, identityAccounts);
        order.verify(purge).eraseFrom("acme-hub", SUBJECT, NOW);
        order.verify(purge).eraseFrom("other-hub", SUBJECT, NOW);
        order.verify(identityAccounts).deleteAccount(SUBJECT);
    }

    /**
     * The person axis, and the two things about it a per-Organization loop cannot give. It runs exactly once rather
     * than once per hub - a row rooted at the person outlives any one of them - and it runs at all for somebody who
     * belongs to none, whose person-rooted rows would otherwise survive their own account erasure.
     */
    @Test
    void erasesPersonRootedDataExactlyOnceEvenAcrossSeveralHubs() {

        givenMemberships(hub("acme-hub"), hub("other-hub"));

        accountErasure.erase(SUBJECT);

        assertThat(personEraser.calls).isOne();
        assertThat(personEraser.erasure.subject()).isEqualTo(SUBJECT);
        assertThat(personEraser.erasure.erasedAt()).isEqualTo(NOW);
        assertThat(personEraser.erasure.surrogateId()).startsWith("erased:");
    }

    @Test
    void erasesPersonRootedDataForSomebodyWhoBelongsToNoHubAtAll() {

        givenMemberships();

        accountErasure.erase(SUBJECT);

        assertThat(personEraser.calls).isOne();
        verifyNoInteractions(purge);
        verify(identityAccounts).deleteAccount(SUBJECT);
    }

    /**
     * The whole point of the step. The tables it erases are scoped on {@code app.current_subject}, which the datasource
     * reads from the authentication in force when the transaction acquires its connection - so an eraser invoked
     * outside {@code SubjectScope.runAs} matches zero rows, silently, and stays green under any connection that owns
     * the tables. Asserting on the authentication at call time is the only thing a mock-level test can prove here, so
     * whether rows actually move under {@code axonia_app} is proven by a role-connected test instead.
     */
    @Test
    void personRootedErasureRunsInsideTheSubjectsOwnScope() {

        givenMemberships(hub("acme-hub"));

        accountErasure.erase(SUBJECT);

        assertThat(personEraser.authentication).isInstanceOf(SubjectAuthentication.class);
        assertThat(((SubjectAuthentication) personEraser.authentication).subject()).isEqualTo(SUBJECT);
    }

    private void givenMemberships(OrganizationMembership... organizationMemberships) {

        when(memberships.membershipsFor(SUBJECT)).thenReturn(List.of(organizationMemberships));
    }

    /** An Organization whose members exercise their own data rights, as a Community Hub's do. */
    private OrganizationMembership hub(String id) {

        rights.exercised.add(id);
        return enterprise(id);
    }

    /** An Organization that exercises its members' data rights itself: the Enterprise answer. */
    private OrganizationMembership enterprise(String id) {

        when(organizations.organization(id))
                .thenReturn(Optional.of(Organization.builder().id(id).name("Name of " + id).build()));
        return new OrganizationMembership(id, id);
    }

    private void givenSoleOwnerOf(String hubId, String communityName) {

        when(roleBindings.isLastOwner(hubId, SUBJECT)).thenReturn(true);
        when(communities.countFixedAtFounding(hubId)).thenReturn(true);
        when(communities.hubCommunityName(hubId)).thenReturn(Optional.of(communityName));
    }

    /**
     * A hand-written fake rather than a Mockito mock: the assertion is about the security context at the moment of the
     * call, which a stubbed answer can capture but a verified interaction cannot.
     */
    private static final class RecordingPersonDataEraser implements PersonDataEraser {

        private int calls;
        private PersonErasure erasure;
        private Authentication authentication;

        @Override
        public ErasureCounts erase(PersonErasure personErasure) {

            calls++;
            erasure = personErasure;
            authentication = SecurityContextHolder.getContext().getAuthentication();
            return new ErasureCounts(1, 0, 1, 0);
        }
    }

    /** The identity provider has not heard of the removal yet, so the Organization is in both lists. */
    @Test
    void anOrganizationStillListedThoughLeftNeverRefuses() {

        // given
        givenMemberships(enterprise("bigcorp"));
        pastMemberships.add("bigcorp");

        // when / then
        assertThat(accountErasure.preflight(SUBJECT).permitted()).isTrue();
        accountErasure.erase(SUBJECT);
        verify(identityAccounts).deleteAccount(SUBJECT);
    }

    /** The other Owner of the second hub leaves between the first look and the lock. */
    @Test
    void becomingTheLastOwnerMeanwhileErasesNothingAndGivesEveryRoleBack() {

        // given
        givenMemberships(hub("first-hub"), hub("second-hub"));
        var former = new FormerOwner("first-hub", SUBJECT, "User One");
        when(owners.standDown("first-hub", SUBJECT)).thenReturn(Optional.of(former));
        when(owners.standDown("second-hub", SUBJECT))
                .thenThrow(new ConflictException("last_owner", "At least one person must keep the Owner role."));

        // when / then
        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("SOLE_OWNER").hasMessageContaining("second-hub").extracting("code")
                .isEqualTo("ACCOUNT_ERASURE_BLOCKED");
        verify(owners).reinstate(former);
        verifyNoInteractions(purge, identityAccounts);
        assertThat(personEraser.calls).isZero();
    }

    @Test
    void aFailureWhileStandingDownGivesEveryRoleBackToo() {

        // given
        givenMemberships(hub("first-hub"), hub("second-hub"));
        var former = new FormerOwner("first-hub", SUBJECT, "User One");
        when(owners.standDown("first-hub", SUBJECT)).thenReturn(Optional.of(former));
        when(owners.standDown("second-hub", SUBJECT)).thenThrow(new IllegalStateException("database down"));

        // when / then
        assertThatThrownBy(() -> accountErasure.erase(SUBJECT)).isInstanceOf(IllegalStateException.class);
        verify(owners).reinstate(former);
        verifyNoInteractions(purge, identityAccounts);
    }

    @Test
    void rolesEndWhereTheRowsStay() {

        // given
        givenMemberships(hub("acme-hub"));
        pastMemberships.add("northwind");

        // when
        accountErasure.erase(SUBJECT);

        // then
        verify(access).unbindUser("northwind", SUBJECT);
        verify(access, never()).unbindUser("acme-hub", SUBJECT);
        verify(purge, never()).eraseFrom("northwind", SUBJECT, NOW);
    }

    /** An Owner who is out may be the only one left, and the Organization keeps their rows, not their account. */
    @Test
    void anOrganizationSomebodyIsOutOfIsNeverAskedForAnotherOwner() {

        // given
        givenMemberships(hub("acme-hub"));
        rights.exercised.add("left-hub");
        pastMemberships.addAll(List.of("left-hub", "northwind"));

        // when
        accountErasure.erase(SUBJECT);

        // then
        verify(owners).standDown("acme-hub", SUBJECT);
        verify(owners, never()).standDown("left-hub", SUBJECT);
        verify(owners, never()).standDown("northwind", SUBJECT);
    }
}
