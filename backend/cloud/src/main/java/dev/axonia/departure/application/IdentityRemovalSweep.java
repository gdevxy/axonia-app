package dev.axonia.departure.application;

import org.springframework.stereotype.Component;

import dev.axonia.organization.api.OrganizationIds;
import dev.axonia.shared.api.schedule.SweepHeartbeat;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Repeats every removal the identity provider has not confirmed. Nobody else would: the person's client signs in again
 * without the Organization, and nothing is left to remove for an Owner. One failure never stops the others.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdentityRemovalSweep {

    private final OrganizationIds organizationIds;
    private final IdentityRemoval identityRemoval;
    private final SweepHeartbeat heartbeat;

    public void tick() {

        heartbeat.record(DepartureMeters.IDENTITY_REMOVAL, () -> organizationIds.all().forEach(this::catchUpIn));
    }

    private void catchUpIn(String organizationId) {

        try {
            OrganizationScope.runAs(organizationId, () -> identityRemoval.overdueIn(organizationId))
                    .forEach(subject -> catchUp(organizationId, subject));
        } catch (RuntimeException ex) {
            log.warn("Overdue identity removals could not be read for Organization '{}'", organizationId, ex);
        }
    }

    private void catchUp(String organizationId, String subject) {

        try {
            OrganizationScope.runAs(organizationId, () -> identityRemoval.catchUp(organizationId, subject));
        } catch (RuntimeException ex) {
            log.warn("An overdue identity removal failed again for Organization '{}'", organizationId, ex);
        }
    }
}
