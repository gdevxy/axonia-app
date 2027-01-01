package dev.axonia.hub.application;

import java.util.HashSet;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.AccessSeeding;
import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.community.api.Communities;
import dev.axonia.community.api.Membership;
import dev.axonia.community.api.Memberships;
import dev.axonia.identity.api.DirectoryUser;
import dev.axonia.identity.api.MemberProfiles;
import dev.axonia.identity.api.UserDirectory.MemberStatus;
import lombok.RequiredArgsConstructor;

/** Everybody who belongs to a hub's one community, newest first. Whoever is out belongs to none and is not listed. */
@Component
@RequiredArgsConstructor
class CommunityRoster {

    private final Communities communities;
    private final Memberships memberships;
    private final OrganizationOwners owners;
    private final MemberProfiles profiles;
    private final AccessSeeding access;

    @Transactional(readOnly = true)
    public List<CommunityMember> of(String hub) {

        var members = memberships.membersOf(hub, communities.getBySlug(hub).id());
        var owning = new HashSet<>(owners.ownersOf(hub));
        var known = profiles.resolve(members.stream().map(Membership::userId).toList()).stream()
                .collect(Collectors.toMap(DirectoryUser::id, Function.identity(), (one, _) -> one));
        return members.stream().map(member -> {
            var profile = known.get(member.userId());
            return CommunityMember.builder().userId(member.userId()).displayName(nameOf(hub, profile))
                    .avatarUrl(profile.avatarUrl()).joinedAt(member.joinedAt()).owner(owning.contains(member.userId()))
                    .build();
        }).toList();
    }

    /**
     * Somebody who joined and has not been back since has no profile yet, and is known by the name they joined with.
     */
    private String nameOf(String hub, DirectoryUser profile) {

        return profile.memberStatus() == MemberStatus.ERASED
                ? access.labelOf(hub, profile.id()).orElse(profile.id())
                : profile.displayName();
    }
}
