package dev.axonia.hub.application;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.community.api.Communities;
import dev.axonia.community.api.CommunityProvisioning;
import dev.axonia.departure.api.Departures;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.CompanySpaces;
import dev.axonia.hub.domain.CommunityInvite;
import dev.axonia.identity.api.MemberPresence;
import dev.axonia.identity.api.MemberPresence.Presence;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import lombok.RequiredArgsConstructor;

/**
 * The local half of accepting a company's link, in one transaction under the RLS scope of the company. It holds the
 * membership lock and asks again what the caller looked up, because a removal, a reset or the switch may have come in
 * between.
 */
@Component
@RequiredArgsConstructor
class CompanyJoining {

    private final OrganizationRegistry organizations;
    private final Departures departures;
    private final CompanySpaces companySpaces;
    private final CommunityInviteStore inviteStore;
    private final MemberPresence presence;
    private final Communities communities;
    private final CommunityProvisioning communityProvisioning;
    private final Clock clock;

    /** The address of the community the link names, null when it names none that is open here. */
    @Transactional
    public String join(CommunityInvite invite, String subject, String communitySlug) {

        var company = invite.organizationId();
        organizations.lockMembershipIfPresent(company).orElseThrow(LiveInvites::notFound);
        departures.requireNotRemoved(company, subject);
        var wasIn = presence.of(company, subject) == Presence.IN;
        if (!companySpaces.of(company).inviteLinks() || !opens(invite, wasIn)) {
            throw LiveInvites.notFound();
        }
        departures.returned(company, subject);
        var community = openCommunity(company, communitySlug);
        var joinedIt = community != null && communityProvisioning.enroll(company, community, subject);
        if (wasIn && !joinedIt) {
            throw new ConflictException(JoiningInTwoSteps.ALREADY_MEMBER, "Already a member of this company");
        }
        return community;
    }

    /** A member needs no use of the link, only that it has not been revoked since it was looked up. */
    private boolean opens(CommunityInvite invite, boolean forAMember) {

        return forAMember
                ? inviteStore.find(invite.organizationId(), invite.id()).filter(now -> now.isOpen(clock.instant()))
                        .isPresent()
                : inviteStore.consumeUse(invite.id());
    }

    private String openCommunity(String company, String slug) {
        return slug != null && communities.nameOfActive(company, slug).isPresent() ? slug : null;
    }
}
