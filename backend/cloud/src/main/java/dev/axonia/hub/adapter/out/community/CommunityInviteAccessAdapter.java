package dev.axonia.hub.adapter.out.community;

import org.springframework.stereotype.Component;

import dev.axonia.community.api.Communities;
import dev.axonia.community.api.CommunityCapabilities;
import dev.axonia.community.api.Memberships;
import dev.axonia.hub.application.port.out.CommunityInviteAccess;
import lombok.RequiredArgsConstructor;

/**
 * Consumer-side adapter over the community context's public API (the expertise CommunityAccessAdapter pattern). A hub's
 * single community shares the hub's slug, so the slug resolves the community directly.
 */
@Component
@RequiredArgsConstructor
class CommunityInviteAccessAdapter implements CommunityInviteAccess {

    private final Communities communityService;
    private final CommunityCapabilities communityCapabilities;
    private final Memberships membershipService;

    @Override
    public boolean canInviteMembers(String hubSlug, String userId) {

        return communityCapabilities.canInviteMembers(communityService.getBySlug(hubSlug).id(), userId);
    }

    @Override
    public boolean isOrganizer(String hubSlug, String userId) {

        return membershipService.isOrganizer(communityService.getBySlug(hubSlug).id(), userId);
    }
}
