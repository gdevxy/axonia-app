package dev.axonia.departure.application;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.application.port.out.ReturnStore;
import dev.axonia.organization.api.Organization;
import dev.axonia.shared.api.error.ConflictException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Adds at the identity provider whoever belongs here again, or for the first time, and is not known there yet. */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdentityReturn implements IdentityCatchUp {

    private final ReturnStore returns;
    private final DepartureStore departures;
    private final IdentityStep step;
    private final IdentityOrganizations identityOrganizations;

    @Override
    @Transactional(readOnly = true)
    public List<String> overdueIn(String organizationId) {

        return returns.pendingIn(organizationId);
    }

    /** Whoever is out again is not added, and going out has settled their return already. */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void catchUp(String organizationId, String subject) {

        step.begin(organizationId, subject).filter(_ -> isDue(organizationId, subject)).ifPresent(organization -> {
            add(organization, subject);
            returns.settled(organizationId, subject);
        });
    }

    private boolean isDue(String organizationId, String subject) {

        return returns.pendingIn(organizationId).contains(subject)
                && departures.reasonOf(organizationId, subject).isEmpty();
    }

    private void add(Organization organization, String subject) {

        var identityOrganizationId = identityOrganizations.ensureHubOrganization(organization.id(),
                organization.name());
        try {
            identityOrganizations.addMember(identityOrganizationId, subject);
        } catch (ConflictException accountGone) {
            log.info("Somebody who belongs to Organization '{}' has no account any more", organization.id(),
                    accountGone);
        }
    }
}
