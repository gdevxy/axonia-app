package dev.axonia.hub.application;

import dev.axonia.hub.domain.Hub;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.organization.api.OrganizationKind;
import lombok.Builder;

/**
 * What a link let somebody into. A company has no card, so all but its id and name is null, and {@code communitySlug}
 * is the community the link named, null when it named none that is open here.
 */
@Builder
public record AcceptedInvite(String id, String address, String name, HubVisibility visibility, String tagline,
        Long memberCount, OrganizationKind kind, String communitySlug) {

    static AcceptedInvite of(Hub hub) {
        return AcceptedInvite.builder().id(hub.id()).address(hub.address()).name(hub.name())
                .visibility(hub.visibility()).tagline(hub.tagline()).memberCount(hub.memberCount())
                .kind(OrganizationKind.HUB).build();
    }
}
