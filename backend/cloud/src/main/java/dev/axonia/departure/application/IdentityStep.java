package dev.axonia.departure.application;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.departure.application.port.out.MemberIdentityLock;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;

/**
 * What every change of a membership at the identity provider holds while it waits for the answer: the Organization is
 * not deleted and nobody else changes the same person's membership there. Everybody else goes on, so no answer, however
 * slow, holds up another person.
 */
@Component
@RequiredArgsConstructor
class IdentityStep {

    private final OrganizationRegistry organizations;
    private final MemberIdentityLock members;

    /** Lasts until the caller's transaction ends. What is read afterwards is current. Empty when it is gone. */
    Optional<Organization> begin(String organizationId, String subject) {

        var organization = organizations.keepFromDeletion(organizationId);
        organization.ifPresent(_ -> members.lock(organizationId, subject));
        return organization;
    }
}
