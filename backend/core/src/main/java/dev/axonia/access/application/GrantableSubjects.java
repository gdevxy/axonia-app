package dev.axonia.access.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.identity.api.EndedMemberships;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import lombok.RequiredArgsConstructor;

/** Who a role may be granted to directly. */
@Component
@RequiredArgsConstructor
public class GrantableSubjects {

    private final EndedMemberships endedMemberships;
    private final OrganizationRegistry organizations;

    /** Locks first, so a membership ending at the same moment either is seen here or takes the new binding with it. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireMembershipNotEnded(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        if (endedMemberships.hasEnded(organizationId, subject)) {
            throw new ConflictException("not_a_member",
                    "This person's membership has ended. A role can be granted once they are back.");
        }
    }
}
