package dev.axonia.hub.adapter.in.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.community.api.CommunityMemberLeft;
import dev.axonia.community.api.CommunityProvisioning;
import dev.axonia.departure.api.Departures;
import dev.axonia.departure.api.MemberLetBackIn;
import dev.axonia.departure.api.MemberRemoved;
import dev.axonia.hub.application.HubKind;
import dev.axonia.hub.application.HubRegistry;
import dev.axonia.hub.application.InviteReset;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubMembershipCascadeListenerTest {

    @Mock
    private HubKind hubKind;
    @Mock
    private HubRegistry hubRegistry;
    @Mock
    private Departures departures;
    @Mock
    private CommunityProvisioning communityProvisioning;
    @Mock
    private InviteReset inviteReset;

    private HubMembershipCascadeListener sut;

    @BeforeEach
    void setUp() {

        sut = new HubMembershipCascadeListener(hubKind, hubRegistry, departures, communityProvisioning, inviteReset);
    }

    @Test
    void leavingAHubsCommunityLeavesTheHubAndDropsTheCount() {

        // given
        when(hubKind.isHub("rust-hub")).thenReturn(true);

        // when
        sut.on(new CommunityMemberLeft("rust-hub", 1L, "sub-2", true));

        // then
        verify(departures).leave("rust-hub", "sub-2");
        verify(hubRegistry).decrementMemberCount("rust-hub");
    }

    @Test
    void anErasureLeavesTheHubWithoutAsking() {

        // given
        when(hubKind.isHub("rust-hub")).thenReturn(true);

        // when
        sut.on(new CommunityMemberLeft("rust-hub", 1L, "sub-2", false));

        // then
        verify(departures).leaveForErasure("rust-hub", "sub-2");
        verify(departures, never()).leave(any(), any());
        verify(hubRegistry).decrementMemberCount("rust-hub");
    }

    @Test
    void leavingACompanysCommunityNeverMeansLeavingTheCompany() {

        // given
        when(hubKind.isHub("acme")).thenReturn(false);

        // when
        sut.on(new CommunityMemberLeft("acme", 1L, "sub-2", true));

        // then
        verifyNoInteractions(departures, hubRegistry);
    }

    @Test
    void aRemovalWithResetRevokesEveryLink() {

        // when
        sut.on(new MemberRemoved("rust-hub", "sub-2", true));

        // then
        verify(inviteReset).revokeAll("rust-hub");
    }

    @Test
    void aRemovalWithoutResetKeepsTheLinks() {

        // when
        sut.on(new MemberRemoved("rust-hub", "sub-2", false));

        // then
        verifyNoInteractions(inviteReset);
    }

    @Test
    void somebodyLetBackIntoAHubIsInItsCommunityAgain() {

        // given
        when(hubKind.isHub("rust-hub")).thenReturn(true);
        when(communityProvisioning.enrollJoiner("rust-hub", "sub-2")).thenReturn(true);

        // when
        sut.on(new MemberLetBackIn("rust-hub", "sub-2"));

        // then
        verify(hubRegistry).incrementMemberCount("rust-hub");
    }

    @Test
    void somebodyStillInTheCommunityIsNotCountedTwice() {

        // given
        when(hubKind.isHub("rust-hub")).thenReturn(true);
        when(communityProvisioning.enrollJoiner("rust-hub", "sub-2")).thenReturn(false);

        // when
        sut.on(new MemberLetBackIn("rust-hub", "sub-2"));

        // then
        verify(hubRegistry, never()).incrementMemberCount(any());
    }

    @Test
    void somebodyLetBackIntoACompanyJoinsNoCommunity() {

        // given
        when(hubKind.isHub("acme")).thenReturn(false);

        // when
        sut.on(new MemberLetBackIn("acme", "sub-2"));

        // then
        verifyNoInteractions(communityProvisioning, hubRegistry);
    }
}
