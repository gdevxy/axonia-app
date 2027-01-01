package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.api.IdentityOrganizationRemovals;
import dev.axonia.broker.application.port.out.IdentityOrganizationRemovalStore;
import dev.axonia.shared.api.schedule.SweepHeartbeat;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IdentityOrganizationRemovalSweepTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-31T04:00:00Z"), ZoneOffset.UTC);

    private final IdentityOrganizationRemovalStore store = mock(IdentityOrganizationRemovalStore.class);
    private final IdentityOrganizationRemovals removals = mock(IdentityOrganizationRemovals.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final IdentityOrganizationRemovalSweep sut = new IdentityOrganizationRemovalSweep(store, removals,
            new SweepHeartbeat(meters, CLOCK, List.of(new BrokerMeters())), CLOCK);

    @Test
    void everyRemovalThatIsDueIsCarriedOutAlthoughOneFails() {

        // given
        when(store.dueBy(CLOCK.instant())).thenReturn(List.of("northwind", "southwind"));
        doThrow(new IllegalStateException("no answer")).when(removals).carryOut("northwind");

        // when
        sut.tick();

        // then
        verify(removals).carryOut("southwind");
        assertThat(meters.get("axonia.sweep.runs").tag("sweep", "identity-organization-removal")
                .tag("outcome", "success").counter().count()).isEqualTo(1.0);
    }
}
