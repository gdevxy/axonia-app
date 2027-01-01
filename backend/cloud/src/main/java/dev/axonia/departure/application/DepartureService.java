package dev.axonia.departure.application;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.AccessSeeding;
import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.community.api.Memberships;
import dev.axonia.departure.api.Departures;
import dev.axonia.departure.api.MemberRemoved;
import dev.axonia.departure.api.MembershipEnded;
import dev.axonia.departure.api.Removal;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.application.port.out.ReturnStore;
import dev.axonia.departure.domain.DepartureReason;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepartureService implements Departures {

    private final DepartureStore departures;
    private final ReturnStore returns;
    private final CurrentDepartures current;
    private final OrganizationRegistry organizations;
    private final OrganizationOwners owners;
    private final AccessSeeding access;
    private final Memberships memberships;
    private final MemberActivation activation;
    private final LimitedIdentityMembership identityMembership;
    private final MemberReturn memberReturn;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public void remove(Removal removal) {

        removeUntold(removal);
        eventPublisher.publishEvent(new IdentityMembershipOutdated(removal.organizationId(), removal.subject()));
    }

    @Override
    @Transactional
    public void removeUntold(Removal removal) {

        var organizationId = removal.organizationId();
        var subject = removal.subject();
        if (subject.equals(removal.removedBy())) {
            throw new ConflictException("cannot_remove_self", "Owners cannot remove themselves.");
        }
        organizations.lockMembership(organizationId);
        if (departures.reasonOf(organizationId, subject).filter(DepartureReason.REMOVED::equals).isEmpty()) {
            requireRemovable(organizationId, subject);
            activation.ensureProfile(organizationId, subject, access.labelOf(organizationId, subject).orElse(null));
        }
        end(organizationId, subject, DepartureReason.REMOVED);
        eventPublisher.publishEvent(new MemberRemoved(organizationId, subject, removal.resetInvites()));
    }

    @Override
    @Transactional
    public void leave(String organizationId, String subject) {

        if (leaves(organizationId, subject)) {
            eventPublisher.publishEvent(new IdentityMembershipOutdated(organizationId, subject));
        }
    }

    @Override
    @Transactional
    public void leaveUntold(String organizationId, String subject) {

        leaves(organizationId, subject);
    }

    /** False when the person is out already. */
    private boolean leaves(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        if (departures.reasonOf(organizationId, subject).isPresent()) {
            return false;
        }
        requireRemovable(organizationId, subject);
        end(organizationId, subject, DepartureReason.LEFT);
        return true;
    }

    @Override
    @Transactional
    public void leaveForErasure(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        if (departures.reasonOf(organizationId, subject).isEmpty()) {
            end(organizationId, subject, DepartureReason.LEFT);
            eventPublisher.publishEvent(new IdentityMembershipOutdated(organizationId, subject));
        }
    }

    /**
     * The identity provider comes first: should the second half fail, the recorded departure still keeps the person
     * out, and asking again completes it.
     */
    @Override
    public void letBackIn(String organizationId, String subject) {

        if (current.reasonOf(organizationId, subject).isEmpty()) {
            return;
        }
        current.requireOwnerMayLetBackIn(organizationId, subject);
        identityMembership.addAheadOfReturn(organizationId, subject);
        memberReturn.letBackIn(organizationId, subject);
        addAgain(organizationId, subject);
    }

    /** An overdue removal may have reached the identity provider in between, and none can any more. */
    private void addAgain(String organizationId, String subject) {

        try {
            identityMembership.confirm(organizationId, subject);
        } catch (RuntimeException ex) {
            log.warn("Could not confirm the identity membership of somebody let back into Organization '{}'",
                    organizationId, ex);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void requireNotRemoved(String organizationId, String subject) {

        if (departures.reasonOf(organizationId, subject).filter(DepartureReason.REMOVED::equals).isPresent()) {
            throw new ForbiddenException("removed_from_organization",
                    "An Owner ended this membership. Only an Owner can let this person back in.");
        }
        current.requireNotSwitchedOff(organizationId, subject);
    }

    @Override
    @Transactional
    public boolean returned(String organizationId, String subject) {

        var wasOut = current.reasonOf(organizationId, subject).isPresent();
        if (wasOut) {
            departures.clear(organizationId, subject);
            activation.reactivate(organizationId, subject);
        }
        returns.record(organizationId, subject);
        return wasOut;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isOut(String organizationId, String subject) {

        return current.reasonOf(organizationId, subject).isPresent();
    }

    private void requireRemovable(String organizationId, String subject) {

        if (current.areUpToTheDirectory(organizationId, subject)) {
            throw new ConflictException("managed_by_directory",
                    "Directory sync manages this person. Removal happens in the directory.");
        }
        owners.requireAnotherOwner(organizationId, subject);
    }

    /**
     * The departure is recorded before the communities are left, because leaving one can ask for this very departure
     * again, and must find it done.
     */
    private void end(String organizationId, String subject, DepartureReason reason) {

        departures.record(organizationId, subject, reason);
        access.unbindUser(organizationId, subject);
        memberships.communityIdsOf(organizationId, subject)
                .forEach(communityId -> memberships.leaveForErasure(organizationId, communityId, subject));
        activation.deactivate(organizationId, subject);
        eventPublisher.publishEvent(new MembershipEnded(organizationId, subject));
    }
}
