package dev.axonia.hub.adapter.out.roundup;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.hub.application.HubKind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubRoundupAvailabilityPolicyTest {

    @Mock
    private HubKind hubKind;

    @InjectMocks
    private HubRoundupAvailabilityPolicy sut;

    @Test
    void aHubHasNoDirectoryToAddressARoundupTo() {

        when(hubKind.isHub("rust-hub")).thenReturn(true);

        assertThat(sut.available("rust-hub")).contains(false);
    }

    @Test
    void anOrganizationThatIsNotAHubIsNotTheHubsToAnswer() {

        assertThat(sut.available("acme")).isEmpty();
    }
}
