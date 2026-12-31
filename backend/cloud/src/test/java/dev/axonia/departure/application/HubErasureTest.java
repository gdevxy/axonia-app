package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.community.application.MembershipService;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.privacy.application.AccountErasure;
import dev.axonia.privacy.application.AccountErasureIncompleteException;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** What the erasure of an account does to a hub the person belongs to, or once did. */
class HubErasureTest extends DepartureTestSupport {

    @Autowired
    private MembershipService membershipService;

    @Autowired
    private AccountErasure accountErasure;

    @Autowired
    private IdentityRemoval identityRemoval;

    @Test
    void erasingAlsoReachesACommunityLeftBefore() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        signInTo(hub, ALICE);
        membershipService.leave(hub);
        when(membershipSource.membershipsFor(ALICE)).thenReturn(List.of());
        SecurityContextHolder.clearContext();

        // when
        accountErasure.erase(ALICE);

        // then
        assertThat(rows("identity_user", "user_id", hub, ALICE)).isZero();
        assertThat(departures(hub, ALICE, "LEFT")).isZero();
        verify(identityAccounts).deleteAccount(ALICE);
    }

    /** An erasure stopped by a guard would be half done. */
    @Test
    void erasingIsNotRefusedWhereLeavingWouldBe() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        asOwner("UPDATE identity_user SET external_id = 'directory-alice' WHERE organization_id = '%s' ".formatted(hub)
                + "AND user_id = '%s'".formatted(ALICE));
        directoryKey(hub);
        when(membershipSource.membershipsFor(ALICE)).thenReturn(List.of(new OrganizationMembership(hub, "Hub")));
        signInTo(hub, ALICE);
        assertThatThrownBy(() -> membershipService.leave(hub)).isInstanceOf(ConflictException.class);
        SecurityContextHolder.clearContext();

        // when
        accountErasure.erase(ALICE);

        // then
        assertThat(communities(hub, ALICE)).isZero();
        assertThat(rows("identity_user", "user_id", hub, ALICE)).isZero();
        verify(identityAccounts).deleteAccount(ALICE);
    }

    @Test
    void erasingLeavesNoDepartureBehind() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        when(membershipSource.membershipsFor(ALICE)).thenReturn(List.of(new OrganizationMembership(hub, "Hub")));
        SecurityContextHolder.clearContext();

        // when
        accountErasure.erase(ALICE);

        // then
        assertThat(communities(hub, ALICE)).isZero();
        assertThat(rows("organization_departure", "subject", hub, ALICE)).isZero();
        assertThat(memberCount(hub)).isOne();
    }

    @Test
    void erasingEndsTheMembershipWhereTheAccountItselfStays() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        when(membershipSource.membershipsFor(ALICE)).thenReturn(List.of(new OrganizationMembership(hub, "Hub")));
        doThrow(new IllegalStateException("unavailable")).when(identityAccounts).deleteAccount(ALICE);
        SecurityContextHolder.clearContext();

        // when
        assertThatThrownBy(() -> accountErasure.erase(ALICE)).isInstanceOf(AccountErasureIncompleteException.class);

        // then
        verify(identityOrganizations, atLeastOnce()).removeMember(hub, ALICE);
    }

    @Test
    void erasingEndsAMembershipTheIdentityProviderHadNotHeardAboutYet() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        doThrow(new IllegalStateException("unavailable")).doNothing().when(identityOrganizations).removeMember(hub,
                ALICE);
        signInTo(hub, ALICE);
        membershipService.leave(hub);
        when(membershipSource.membershipsFor(ALICE)).thenReturn(List.of());
        SecurityContextHolder.clearContext();

        // when
        accountErasure.erase(ALICE);

        // then
        assertThat(rows("organization_departure", "subject", hub, ALICE)).isZero();
        verify(identityOrganizations, times(2)).removeMember(hub, ALICE);
    }

    @Test
    void erasingCompletesWhereTheIdentityProviderKeepsTheMembership() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        when(membershipSource.membershipsFor(ALICE)).thenReturn(List.of(new OrganizationMembership(hub, "Hub")));
        doThrow(new IllegalStateException("unavailable")).when(identityOrganizations).removeMember(hub, ALICE);
        SecurityContextHolder.clearContext();

        // when
        accountErasure.erase(ALICE);

        // then
        assertThat(rows("identity_user", "user_id", hub, ALICE)).isZero();
        verify(identityAccounts).deleteAccount(ALICE);
    }

    @Test
    void somebodyWhoJoinedAgainSinceKeepsTheirMembership() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);

        // when
        OrganizationScope.runAs(hub, () -> identityRemoval.erased(hub, ALICE));

        // then
        verify(identityOrganizations, never()).removeMember(hub, ALICE);
    }
}
