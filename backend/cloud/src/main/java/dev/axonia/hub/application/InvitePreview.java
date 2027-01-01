package dev.axonia.hub.application;

import dev.axonia.organization.api.OrganizationKind;
import lombok.Builder;

/**
 * What a valid invite code reveals: the same card facts the public preview of a community shows, plus who invited. For
 * a private community this is the sanctioned reveal, reachable only through a live code. A company has no card, so its
 * name and the community the link names are all there is to show.
 */
@Builder
public record InvitePreview(String id, String address, String name, String tagline, Long memberCount, String badgeUrl,
        String accentColor, String inviterName, OrganizationKind kind, String communityName) {
}
