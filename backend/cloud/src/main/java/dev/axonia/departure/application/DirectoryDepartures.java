package dev.axonia.departure.application;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.departure.api.MembershipEnded;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.application.port.out.ReturnStore;
import dev.axonia.departure.domain.DepartureReason;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;

/**
 * Follows what a directory says about somebody. Nothing else of theirs changes, so whoever is switched on again finds
 * their roles and communities as they were. An Owner's own removal stands whatever the directory says.
 */
@Component
@RequiredArgsConstructor
public class DirectoryDepartures {

    private final DepartureStore departures;
    private final ReturnStore returns;
    private final OrganizationRegistry organizations;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void switchedOff(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        switch (departures.reasonOf(organizationId, subject).orElse(DepartureReason.LEFT)) {
            case REMOVED -> departures.noteDirectory(organizationId, subject, true);
            case LEFT -> {
                departures.record(organizationId, subject, DepartureReason.DIRECTORY);
                eventPublisher.publishEvent(new MembershipEnded(organizationId, subject));
                eventPublisher.publishEvent(new IdentityMembershipOutdated(organizationId, subject));
            }
            case DIRECTORY -> {
            }
        }
    }

    /** A person who left is back too, because leaving sets no block and the directory is a way in. */
    @Transactional
    public void switchedOn(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        departures.reasonOf(organizationId, subject).ifPresent(reason -> {
            if (reason == DepartureReason.REMOVED) {
                departures.noteDirectory(organizationId, subject, false);
            } else {
                bringBack(organizationId, subject);
            }
        });
    }

    private void bringBack(String organizationId, String subject) {

        departures.clear(organizationId, subject);
        returns.record(organizationId, subject);
        eventPublisher.publishEvent(new IdentityMembershipOutdated(organizationId, subject));
    }
}
