package dev.axonia.hub.adapter.out.privacy;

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
class HubExportLabelPolicyTest {

    @Mock
    private HubCards hubCards;

    @InjectMocks
    private HubExportLabelPolicy sut;

    @Test
    void aHubIsLabelledByItsPublicAddress() {

        when(hubCards.card("rust-hub"))
                .thenReturn(Optional.of(HubCard.builder().id("rust-hub").publicAddress("rustaceans").build()));

        assertThat(sut.label("rust-hub")).contains("rustaceans");
    }

    @Test
    void aHubWithNoPublicAddressHasNoLabel() {

        when(hubCards.card("rust-hub")).thenReturn(Optional.of(HubCard.builder().id("rust-hub").build()));

        assertThat(sut.label("rust-hub")).isEmpty();
    }

    @Test
    void anOrganizationWithNoHubCardIsNotTheHubsToLabel() {

        when(hubCards.card("acme")).thenReturn(Optional.empty());

        assertThat(sut.label("acme")).isEmpty();
    }
}
