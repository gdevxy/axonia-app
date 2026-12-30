package dev.axonia.hub.adapter.out.community;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import dev.axonia.community.api.Communities;
import dev.axonia.community.api.Community;
import dev.axonia.community.api.CommunityCapabilities;
import dev.axonia.community.api.Memberships;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommunityInviteAccessAdapterTest {

    @Mock
    private Communities communityService;
    @Mock
    private CommunityCapabilities communityCapabilities;
    @Mock
    private Memberships membershipService;

    @InjectMocks
    private CommunityInviteAccessAdapter sut;

    private void stubCommunity() {
        when(communityService.getBySlug("rust-hub")).thenReturn(Community.builder().id(7L).slug("rust-hub").build());
    }

    @Test
    void canInviteMembers_delegatesThroughTheHubsSingleCommunity() {
        // given
        stubCommunity();
        when(communityCapabilities.canInviteMembers(7L, "sub-1")).thenReturn(true);

        // when / then
        assertThat(sut.canInviteMembers("rust-hub", "sub-1")).isTrue();
    }

    @Test
    void isOrganizer_delegatesThroughTheHubsSingleCommunity() {
        // given
        stubCommunity();
        when(membershipService.isOrganizer(7L, "sub-1")).thenReturn(false);

        // when / then
        assertThat(sut.isOrganizer("rust-hub", "sub-1")).isFalse();
    }
}
