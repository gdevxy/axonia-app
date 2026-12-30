package dev.axonia.hub.adapter.out.community;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.hub.application.HubKind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubCommunityCountPolicyTest {

    @Mock
    private HubKind hubKind;

    @InjectMocks
    private HubCommunityCountPolicy sut;

    @Test
    void aHubHoldsExactlyTheOneCommunityItWasCreatedWith() {

        when(hubKind.isHub("rust-hub")).thenReturn(true);

        assertThat(sut.countFixedAtFounding("rust-hub")).contains(true);
    }

    @Test
    void anOrganizationThatIsNotAHubIsNotTheHubsToAnswer() {

        assertThat(sut.countFixedAtFounding("acme")).isEmpty();
    }
}
