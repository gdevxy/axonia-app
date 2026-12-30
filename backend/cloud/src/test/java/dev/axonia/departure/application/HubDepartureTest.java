package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.community.application.MembershipService;
import dev.axonia.departure.domain.MembershipState;
import dev.axonia.hub.application.CreateInviteRequest;
import dev.axonia.hub.application.InviteService;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.api.spi.OrganizationMembershipSource.OrganizationMembership;
import dev.axonia.privacy.application.AccountErasure;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A hub's ways out and in: its community, Discover, its links, and the erasure of an account. */
class HubDepartureTest extends DepartureTestSupport {

    @Autowired
    private UserDirectory userDirectory;

    @Autowired
    private MemberRemovals removals;

    @Autowired
    private MembershipService membershipService;

    @Autowired
    private InviteService inviteService;

    @Autowired
    private AccountErasure accountErasure;

    @Test
    void aRemovedPersonCannotJoinFromDiscover() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PUBLIC);
        removeAlice(hub, false);
        signInTo(null, ALICE);

        // when / then
        assertThatThrownBy(() -> hubService.join(hub)).isInstanceOf(ForbiddenException.class).extracting("code")
                .isEqualTo("removed_from_organization");
        assertAliceIsOut(hub);
        verify(identityOrganizations, never()).addMember(any(), eq(ALICE));
    }

    @Test
    void aRemovedPersonCannotUseTheOldLink() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        var code = linkOf(hub);
        removeAlice(hub, false);
        signInTo(null, ALICE);

        // when / then
        assertThatThrownBy(() -> hubService.acceptInvite(code)).isInstanceOf(ForbiddenException.class)
                .extracting("code").isEqualTo("removed_from_organization");
        assertAliceIsOut(hub);
        assertThat(countAsOwner("SELECT use_count FROM community_invite WHERE code = '%s'".formatted(code))).isZero();
    }

    @Test
    void aRemovedPersonCannotUseANewLink() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        removeAlice(hub, true);
        var code = linkOf(hub);
        signInTo(null, ALICE);

        // when / then
        assertThatThrownBy(() -> hubService.acceptInvite(code)).isInstanceOf(ForbiddenException.class);
        assertAliceIsOut(hub);
    }

    @Test
    void somebodyWhoLeftComesBackByLink() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        var code = linkOf(hub);
        signInTo(hub, ALICE);
        membershipService.leave(hub);
        assertThat(departures(hub, ALICE, "LEFT")).isOne();
        assertThat(memberCount(hub)).isOne();
        signInTo(null, ALICE);

        // when
        hubService.acceptInvite(code);

        // then
        assertThat(departures(hub, ALICE, "LEFT")).isZero();
        assertThat(bindings(hub, ALICE)).isOne();
        assertThat(communities(hub, ALICE)).isOne();
        assertThat(active(hub, ALICE)).isTrue();
        assertThat(memberCount(hub)).isEqualTo(2);
    }

    @Test
    void removingWithResetRevokesEveryLink() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        var first = linkOf(hub);
        var second = linkOf(hub);
        signInTo(hub, OLIVIA);
        assertThat(removals.standingOf(ALICE).resettableInvites()).isTrue();

        // when
        removeAlice(hub, true);

        // then
        assertThat(removals.standingOf(ALICE).resettableInvites()).isFalse();
        signInTo(null, BOB);
        assertThatThrownBy(() -> hubService.acceptInvite(first)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> hubService.acceptInvite(second)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void removingWithoutResetKeepsTheLink() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        var code = linkOf(hub);

        // when
        removeAlice(hub, false);

        // then
        signInTo(null, BOB);
        hubService.acceptInvite(code);
        assertThat(communities(hub, BOB)).isOne();
    }

    @Test
    void somebodyLetBackInIsInTheCommunityAndCountedAgain() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        removeAlice(hub, false);
        assertThat(memberCount(hub)).isOne();

        // when
        removals.letBackIn(ALICE);

        // then
        assertThat(communities(hub, ALICE)).isOne();
        assertThat(bindings(hub, ALICE)).isOne();
        assertThat(memberCount(hub)).isEqualTo(2);
        assertThat(removals.standingOf(ALICE).state()).isEqualTo(MembershipState.PRESENT);
    }

    /** Somebody who joined and has not opened the hub since has no profile, and can be removed all the same. */
    @Test
    void aJoinerWithoutAProfileIsRemoved() throws SQLException {

        // given
        var hub = hub(HubVisibility.PUBLIC);
        signInTo(null, ALICE);
        hubService.join(hub);

        // when
        removeAlice(hub, false);

        // then
        assertAliceIsOut(hub);
        assertThat(removals.standingOf(ALICE).state()).isEqualTo(MembershipState.REMOVED);
        assertThat(userDirectory.byIds(hub, List.of(ALICE))).extracting(UserDirectory.DirectoryUser::status)
                .containsExactly(UserDirectory.MemberStatus.DEACTIVATED);
        assertThat(countAsOwner("SELECT count(*) FROM identity_user WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(hub, ALICE))).isOne();
    }

    @Test
    void aSoleOwnerWithAnotherOrganizerCannotLeave() throws SQLException {

        // given
        var hub = hubWithAlice(HubVisibility.PRIVATE);
        asOwner("UPDATE memberships SET role = 'ORGANIZER' WHERE organization_id = '%s'".formatted(hub));
        signInTo(hub, OLIVIA);

        // when / then
        assertThatThrownBy(() -> membershipService.leave(hub)).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("last_owner");
        assertThat(communities(hub, OLIVIA)).isOne();
        assertThat(memberCount(hub)).isEqualTo(2);
    }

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

    private String hubWithAlice(HubVisibility visibility) throws SQLException {

        var hub = hub(visibility);
        member(hub, ALICE);
        asOwner("UPDATE hub_card SET member_count = 2 WHERE organization_id = '%s'".formatted(hub));
        return hub;
    }

    private String linkOf(String hub) {

        signInTo(hub, OLIVIA);
        return inviteService.create(hub, new CreateInviteRequest(null, null)).code();
    }

    private void removeAlice(String hub, boolean resetInvites) {

        signInTo(hub, OLIVIA);
        removals.remove(ALICE, resetInvites);
    }

    private static void assertAliceIsOut(String hub) throws SQLException {

        assertThat(departures(hub, ALICE, "REMOVED")).isOne();
        assertThat(bindings(hub, ALICE)).isZero();
        assertThat(communities(hub, ALICE)).isZero();
    }
}
