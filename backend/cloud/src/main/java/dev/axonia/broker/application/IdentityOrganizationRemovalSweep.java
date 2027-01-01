package dev.axonia.broker.application;

import java.time.Clock;

import org.springframework.stereotype.Component;

import dev.axonia.broker.api.IdentityOrganizationRemovals;
import dev.axonia.broker.application.port.out.IdentityOrganizationRemovalStore;
import dev.axonia.shared.api.schedule.SweepHeartbeat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Repeats at the identity provider every removal of an Organization that is still due. */
@Component
@RequiredArgsConstructor
@Slf4j
public class IdentityOrganizationRemovalSweep {

    private final IdentityOrganizationRemovalStore store;
    private final IdentityOrganizationRemovals removals;
    private final SweepHeartbeat heartbeat;
    private final Clock clock;

    public void tick() {

        heartbeat.record(BrokerMeters.IDENTITY_ORGANIZATION_REMOVAL, () -> {
            for (var organizationId : store.dueBy(clock.instant())) {
                try {
                    removals.carryOut(organizationId);
                } catch (RuntimeException e) {
                    log.warn("Removing organization {} at the identity provider failed: {}", organizationId,
                            e.getClass().getSimpleName());
                }
            }
        });
    }
}
