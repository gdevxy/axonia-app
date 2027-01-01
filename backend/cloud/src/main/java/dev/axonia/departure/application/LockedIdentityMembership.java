package dev.axonia.departure.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.application.port.out.ReturnStore;
import dev.axonia.organization.api.Organization;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

/** Adds members at the identity provider only while the Organization is there. */
@Component
@RequiredArgsConstructor
class LockedIdentityMembership {

    private final IdentityStep step;
    private final DepartureStore departures;
    private final ReturnStore returns;
    private final IdentityOrganizations identityOrganizations;

    /** False, with nothing done, when the Organization is gone. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean confirm(String organizationId, String subject) {

        var organization = step.begin(organizationId, subject);
        organization.filter(_ -> departures.reasonOf(organizationId, subject).isEmpty()).ifPresent(present -> {
            add(present, subject);
            returns.settled(organizationId, subject);
        });
        return organization.isPresent();
    }

    /** For somebody still recorded as out, whose return here follows. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void addAheadOfReturn(String organizationId, String subject) {

        add(step.begin(organizationId, subject)
                .orElseThrow(() -> new NotFoundException("Organization not found: " + organizationId)), subject);
    }

    private void add(Organization organization, String subject) {
        identityOrganizations.addMember(
                identityOrganizations.ensureHubOrganization(organization.id(), organization.name()), subject);
    }
}
