package dev.axonia.departure.application;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;

/**
 * Brings back whoever a directory switched on through an instance that records no departures, which runs beside this
 * one during a deployment: their profile is on while their departure still stands.
 */
@Component
@RequiredArgsConstructor
class DirectoryReturn implements IdentityCatchUp {

    private final DepartureStore departures;
    private final DirectoryDepartures directoryDepartures;
    private final OrganizationRegistry organizations;
    private final MemberActivation activation;

    @Override
    @Transactional(readOnly = true)
    public List<String> overdueIn(String organizationId) {

        return List.copyOf(switchedOnMeanwhile(organizationId));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void catchUp(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        if (switchedOnMeanwhile(organizationId).contains(subject)) {
            directoryDepartures.switchedOn(organizationId, subject);
        }
    }

    private Set<String> switchedOnMeanwhile(String organizationId) {

        return activation.switchedOnAmong(organizationId, departures.subjectsSwitchedOffIn(organizationId));
    }
}
