package dev.axonia.departure.application;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.community.api.Memberships;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;

/** Ends at the identity provider what has ended here. */
@Component
@RequiredArgsConstructor
public class IdentityRemoval implements IdentityCatchUp {

    private final DepartureStore departures;
    private final OrganizationRegistry organizations;
    private final IdentityOrganizations identityOrganizations;
    private final Memberships memberships;

    @Override
    @Transactional(readOnly = true)
    public List<String> overdueIn(String organizationId) {

        return departures.pendingAtIdentityProvider(organizationId);
    }

    /** Holds the membership lock throughout, so that nobody who is let back in meanwhile is removed afterwards. */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void catchUp(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        if (departures.pendingAtIdentityProvider(organizationId).contains(subject)) {
            identityOrganizations.removeMember(organizationId, subject);
            departures.identityProviderTold(organizationId, subject);
        }
    }

    /** Nothing is recorded of somebody erased, so only having joined again since keeps their membership. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void erased(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        if (memberships.communityIdsOf(organizationId, subject).isEmpty()) {
            identityOrganizations.removeMember(organizationId, subject);
        }
    }
}
