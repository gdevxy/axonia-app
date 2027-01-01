package dev.axonia.hub.application;

import java.time.Clock;
import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.community.api.Memberships;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.CompanySpaces;
import dev.axonia.hub.domain.CommunityInvite;
import dev.axonia.identity.api.MemberPresence;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationLifecycleState;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * The invite links that open something right now. Every other code is answered alike, whatever the reason, so a dead
 * link says no more than one that never existed.
 */
@Component
@RequiredArgsConstructor
public class LiveInvites {

    private final CommunityInviteStore inviteStore;
    private final Organizations organizations;
    private final CompanySpaces companySpaces;
    private final Memberships memberships;
    private final MemberPresence presence;
    private final Clock clock;

    /** Enters the scope of the Organization by itself, because whoever holds a link need not belong to it. */
    public LiveInvite require(String code) {

        return inviteStore.findByCode(code).filter(invite -> invite.isUsable(clock.instant()))
                .flatMap(this::withOrganization).orElseThrow(LiveInvites::notFound);
    }

    /**
     * The same for somebody who accepts. A hub's link that is used up still answers its members, who need no use of it.
     */
    public LiveInvite requireFor(String code, String subject) {

        return inviteStore.findByCode(code).filter(invite -> invite.isOpen(clock.instant()))
                .flatMap(this::withOrganization)
                .filter(live -> !live.invite().isUsedUp() || isInHub(live.organization(), subject))
                .orElseThrow(LiveInvites::notFound);
    }

    private boolean isInHub(Organization organization, String subject) {

        var id = organization.id();
        return organization.kind() == OrganizationKind.HUB && OrganizationScope.runAs(id,
                () -> !presence.isOut(id, subject) && !memberships.communityIdsOf(id, subject).isEmpty());
    }

    static NotFoundException notFound() {
        return new NotFoundException("Invite not found");
    }

    private Optional<LiveInvite> withOrganization(CommunityInvite invite) {

        var id = invite.organizationId();
        return OrganizationScope.runAs(id, () -> organizations.byId(id).filter(this::takesPeopleIn)
                .map(organization -> new LiveInvite(invite, organization)));
    }

    private boolean takesPeopleIn(Organization organization) {

        return organization.lifecycleState() == OrganizationLifecycleState.ACTIVE
                && (organization.kind() == OrganizationKind.HUB || companySpaces.of(organization.id()).inviteLinks());
    }

    public record LiveInvite(CommunityInvite invite, Organization organization) {
    }
}
