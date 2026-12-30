package dev.axonia.hub.adapter.out.organization;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubMemberCountPolicyTest {

    @Mock
    private HubCards hubCards;

    @InjectMocks
    private HubMemberCountPolicy sut;

    @Test
    void aHubIsCountedByTheCounterItsJoinsMaintain() {

        when(hubCards.card("rust-hub"))
                .thenReturn(Optional.of(HubCard.builder().id("rust-hub").memberCount(12L).build()));

        assertThat(sut.memberCount("rust-hub")).contains(12L);
    }

    @Test
    void anOrganizationWithNoHubCardIsNotTheHubsToCount() {

        when(hubCards.card("acme")).thenReturn(Optional.empty());

        assertThat(sut.memberCount("acme")).isEmpty();
    }
}
