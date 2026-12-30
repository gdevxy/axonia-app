package dev.axonia.identity.api;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ForbiddenException;
import lombok.RequiredArgsConstructor;

/**
 * Stands before every write that makes somebody belong somewhere in an Organization. A request that was let in before a
 * membership ended may still be running after it, and must not leave a row behind.
 */
@Component
@RequiredArgsConstructor
public class MembershipGate {

    private final OrganizationRegistry organizations;
    private final EndedMemberships endedMemberships;

    /** Locks first, so a membership ending at the same moment either is seen here or takes the new row with it. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireNotEnded(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        if (endedMemberships.hasEnded(organizationId, subject)) {
            throw new ForbiddenException("membership_ended", "This membership has ended.");
        }
    }
}
