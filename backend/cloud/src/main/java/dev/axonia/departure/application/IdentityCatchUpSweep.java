package dev.axonia.departure.application;

import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.organization.api.OrganizationIds;
import dev.axonia.shared.api.schedule.SweepHeartbeat;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Repeats every removal and every return the identity provider has not confirmed. Nobody else would: a removed person's
 * client signs in again without the Organization, and a returned one is not offered it. One failure never stops the
 * others.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdentityCatchUpSweep {

    private final OrganizationIds organizationIds;
    private final List<IdentityCatchUp> catchUps;
    private final SweepHeartbeat heartbeat;

    public void tick() {

        heartbeat.record(DepartureMeters.IDENTITY_REMOVAL, () -> organizationIds.all()
                .forEach(organizationId -> catchUps.forEach(catchUp -> catchUpIn(organizationId, catchUp))));
    }

    private void catchUpIn(String organizationId, IdentityCatchUp catchUp) {

        try {
            OrganizationScope.runAs(organizationId, () -> catchUp.overdueIn(organizationId))
                    .forEach(subject -> settle(organizationId, subject, catchUp));
        } catch (RuntimeException ex) {
            log.warn("Overdue identity changes could not be read for Organization '{}'", organizationId, ex);
        }
    }

    private void settle(String organizationId, String subject, IdentityCatchUp catchUp) {

        try {
            OrganizationScope.runAs(organizationId, () -> catchUp.catchUp(organizationId, subject));
        } catch (RuntimeException ex) {
            log.warn("An overdue identity change failed again for Organization '{}'", organizationId, ex);
        }
    }
}
