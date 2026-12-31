package dev.axonia.departure.application;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.organization.api.OrganizationIds;
import dev.axonia.shared.api.schedule.SweepHeartbeat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class IdentityCatchUpSweepTest {

    @Mock
    private OrganizationIds organizationIds;

    @Mock
    private IdentityRemoval identityRemoval;

    @Mock
    private SweepHeartbeat heartbeat;

    @Mock
    private IdentityReturn identityReturn;

    private IdentityCatchUpSweep sut;

    @BeforeEach
    void theHeartbeatRunsWhatItRecords() {

        sut = new IdentityCatchUpSweep(organizationIds, List.of(identityRemoval, identityReturn), heartbeat);
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(1).run();
            return null;
        }).when(heartbeat).record(eq(DepartureMeters.IDENTITY_REMOVAL), any());
        when(organizationIds.all()).thenReturn(List.of("acme", "globex"));
    }

    @Test
    void oneFailedRemovalDoesNotStopTheOthers() {

        // given
        when(identityRemoval.overdueIn("acme")).thenReturn(List.of("alice", "bob"));
        when(identityRemoval.overdueIn("globex")).thenReturn(List.of("carol"));
        doThrow(new IllegalStateException("kc down")).when(identityRemoval).catchUp("acme", "alice");

        // when
        sut.tick();

        // then
        verify(identityRemoval).catchUp("acme", "bob");
        verify(identityRemoval).catchUp("globex", "carol");
    }

    @Test
    void anOrganizationThatCannotBeReadDoesNotStopTheOthers() {

        // given
        when(identityRemoval.overdueIn("acme")).thenThrow(new IllegalStateException("database down"));
        when(identityRemoval.overdueIn("globex")).thenReturn(List.of("carol"));

        // when
        sut.tick();

        // then
        verify(identityRemoval).catchUp("globex", "carol");
    }

    @Test
    void returnsAreRepeatedBesideRemovalsThatFail() {

        // given
        when(identityRemoval.overdueIn("acme")).thenThrow(new IllegalStateException("database down"));
        when(identityReturn.overdueIn("acme")).thenReturn(List.of("dave"));

        // when
        sut.tick();

        // then
        verify(identityReturn).catchUp("acme", "dave");
    }
}
