package dev.axonia.hub.adapter.out.access;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.hub.application.HubKind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubDirectoryGroupsPolicyTest {

    @Mock
    private HubKind hubKind;

    @InjectMocks
    private HubDirectoryGroupsPolicy sut;

    @Test
    void aHubBrokersNoDirectorySoNoGroupApplies() {

        when(hubKind.isHub("rust-hub")).thenReturn(true);

        assertThat(sut.groupsApply("rust-hub")).contains(false);
    }

    @Test
    void anOrganizationThatIsNotAHubIsNotTheHubsToAnswer() {

        assertThat(sut.groupsApply("acme")).isEmpty();
    }
}
