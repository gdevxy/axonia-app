package dev.axonia.departure.application;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.application.port.out.ReturnStore;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Starts again at the identity provider what the directory started again here. */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdentityReturn implements IdentityCatchUp {

    private final ReturnStore returns;
    private final DepartureStore departures;
    private final OrganizationRegistry organizations;
    private final IdentityOrganizations identityOrganizations;

    @Override
    @Transactional(readOnly = true)
    public List<String> overdueIn(String organizationId) {

        return returns.pendingIn(organizationId);
    }

    /** Holds the membership lock throughout, so that nobody who is out again meanwhile is added afterwards. */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void catchUp(String organizationId, String subject) {

        var organization = organizations.lockMembership(organizationId);
        if (!returns.pendingIn(organizationId).contains(subject)) {
            return;
        }
        if (departures.reasonOf(organizationId, subject).isEmpty()) {
            add(organization, subject);
        }
        returns.settled(organizationId, subject);
    }

    private void add(Organization organization, String subject) {

        var identityOrganizationId = identityOrganizations.ensureHubOrganization(organization.id(),
                organization.name());
        try {
            identityOrganizations.addMember(identityOrganizationId, subject);
        } catch (ConflictException accountGone) {
            log.info("Somebody switched on again in Organization '{}' has no account any more", organization.id(),
                    accountGone);
        }
    }
}
