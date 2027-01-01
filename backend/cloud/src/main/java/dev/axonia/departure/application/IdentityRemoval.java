package dev.axonia.departure.application;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.community.api.Memberships;
import dev.axonia.departure.application.port.out.DepartureStore;
import lombok.RequiredArgsConstructor;

/** Ends at the identity provider what has ended here. */
@Component
@RequiredArgsConstructor
public class IdentityRemoval implements IdentityCatchUp {

    private final DepartureStore departures;
    private final IdentityStep step;
    private final IdentityOrganizations identityOrganizations;
    private final Memberships memberships;

    @Override
    @Transactional(readOnly = true)
    public List<String> overdueIn(String organizationId) {

        return departures.pendingAtIdentityProvider(organizationId);
    }

    /**
     * Whoever is let back in meanwhile is added again after it, because that waits for its turn. Somebody whose account
     * is gone has nothing left to be kept out of.
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void catchUp(String organizationId, String subject) {

        if (step.begin(organizationId, subject).isPresent()
                && departures.pendingAtIdentityProvider(organizationId).contains(subject)) {
            identityOrganizations.removeMember(organizationId, subject);
            if (identityOrganizations.isAccountGone(subject)) {
                departures.forget(organizationId, subject);
            }
            departures.identityProviderTold(organizationId, subject);
        }
    }

    /** Nothing is recorded of somebody erased, so only having joined again since keeps their membership. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void erased(String organizationId, String subject) {

        if (step.begin(organizationId, subject).isPresent()
                && memberships.communityIdsOf(organizationId, subject).isEmpty()) {
            identityOrganizations.removeMember(organizationId, subject);
        }
    }
}
