package dev.axonia.departure.application;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.community.api.Memberships;
import dev.axonia.departure.api.Departures;
import dev.axonia.departure.api.Removal;
import dev.axonia.departure.api.spi.ResettableInvites;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.domain.MembershipStanding;
import dev.axonia.departure.domain.MembershipState;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.security.CurrentToken;
import lombok.RequiredArgsConstructor;

/** What an Owner may do to somebody else's membership of the current Organization, and a member to their own. */
@Service
@RequiredArgsConstructor
public class MemberRemovals {

    private final Departures departures;
    private final DepartureStore store;
    private final Organizations organizations;
    private final OrganizationOwners owners;
    private final MemberActivation activation;
    private final MemberProfile profile;
    private final Memberships memberships;
    private final List<ResettableInvites> resettableInvites;

    @Transactional(readOnly = true)
    public MembershipStanding standingOf(String subject) {

        var organizationId = requireOwnedOrganization();
        requireKnown(organizationId, subject);
        return MembershipStanding.builder()
                .state(store.reasonOf(organizationId, subject).map(MembershipState::after)
                        .orElse(MembershipState.PRESENT))
                .directoryManaged(activation.isDirectoryManaged(organizationId, subject))
                .lastOwner(owners.isLastOwner(organizationId, subject))
                .resettableInvites(resettableInvites.stream().anyMatch(invites -> invites.existIn(organizationId)))
                .build();
    }

    public void remove(String subject, boolean resetInvites) {

        var organizationId = requireOwnedOrganization();
        requireKnown(organizationId, subject);
        departures.remove(Removal.builder().organizationId(organizationId).subject(subject)
                .removedBy(CurrentToken.subject()).resetInvites(resetInvites).build());
    }

    public void letBackIn(String subject) {

        var organizationId = requireOwnedOrganization();
        requireKnown(organizationId, subject);
        departures.letBackIn(organizationId, subject);
    }

    /** A hub has one community, and leaving that is how its membership ends. */
    public void leave() {

        var organization = organizations.current();
        if (organization.kind() == OrganizationKind.HUB) {
            throw new ConflictException("COMMUNITY_MEMBERSHIP", "Leaving the community ends this membership.");
        }
        departures.leave(organization.id(), CurrentToken.subject());
    }

    private String requireOwnedOrganization() {

        var organizationId = organizations.current().id();
        if (!owners.callerHoldsOwnerRole(organizationId)) {
            throw new ForbiddenException("Only an Owner can end a membership or restore it.");
        }
        return organizationId;
    }

    /** Somebody who joined a hub and has not been back since has a membership and no profile yet. */
    private void requireKnown(String organizationId, String subject) {

        var known = profile.of(organizationId, subject).isPresent()
                || store.reasonOf(organizationId, subject).isPresent()
                || !memberships.communityIdsOf(organizationId, subject).isEmpty();
        if (!known) {
            throw new NotFoundException("Member not found: " + subject);
        }
    }
}
