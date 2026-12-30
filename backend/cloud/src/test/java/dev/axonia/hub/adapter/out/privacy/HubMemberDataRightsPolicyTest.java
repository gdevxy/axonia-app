package dev.axonia.hub.adapter.out.privacy;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.hub.application.HubKind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubMemberDataRightsPolicyTest {

    @Mock
    private HubKind hubKind;

    @InjectMocks
    private HubMemberDataRightsPolicy sut;

    @Test
    void aHubsMembersExerciseTheirOwnDataRights() {

        when(hubKind.isHub("rust-hub")).thenReturn(true);

        assertThat(sut.exercisedByMembers("rust-hub")).contains(true);
    }

    @Test
    void anOrganizationThatIsNotAHubIsNotTheHubsToAnswer() {

        assertThat(sut.exercisedByMembers("acme")).isEmpty();
    }
}
