package dev.axonia.hub.adapter.out.departure;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.domain.CommunityInvite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubInviteLinksTest {

    private static final Instant NOW = Instant.parse("2027-01-05T10:00:00Z");

    @Mock
    private CommunityInviteStore inviteStore;

    @Test
    void onlyALinkThatStillWorksCanBeReset() {

        // given
        var sut = new HubInviteLinks(inviteStore, Clock.fixed(NOW, ZoneOffset.UTC));
        var dead = CommunityInvite.builder().organizationId("rust-hub").expiresAt(NOW.minusSeconds(1)).build();
        var live = CommunityInvite.builder().organizationId("rust-hub").build();
        when(inviteStore.listNewestFirst("dead-hub")).thenReturn(List.of(dead));
        when(inviteStore.listNewestFirst("rust-hub")).thenReturn(List.of(dead, live));

        // when / then
        assertThat(sut.existIn("dead-hub")).isFalse();
        assertThat(sut.existIn("rust-hub")).isTrue();
    }
}
