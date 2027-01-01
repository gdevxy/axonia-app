package dev.axonia.hub.application;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.community.api.Communities;
import dev.axonia.hub.application.LiveInvites.LiveInvite;
import dev.axonia.hub.application.port.out.CommunityInviteAccess;
import dev.axonia.hub.application.port.out.CommunityInviteStore;
import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.CommunityInvite;
import dev.axonia.hub.domain.Invite;
import dev.axonia.hub.domain.InviteCodes;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.media.api.MediaLinks;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * Invite-link management, org-scoped: callers act inside their own hub. Creation is open to whoever holds the
 * community's canInviteMembers capability (organizer, or member where the axis is open); listing and revocation follow
 * the rule "creators handle their own links, organizers handle any".
 */
@Service
@RequiredArgsConstructor
public class InviteService {

    private final CommunityInviteStore inviteStore;
    private final CommunityInviteAccess inviteAccess;
    private final Organizations organizations;
    private final OrganizationRegistry registry;
    private final ClaimsReader claimsReader;
    private final UserDirectory userDirectory;
    private final HubCards hubCards;
    private final MediaLinks mediaLinks;
    private final LiveInvites liveInvites;
    private final Communities communities;

    @Transactional
    public Invite create(String slug, CreateInviteRequest request) {
        requireOwnHub(slug);
        var claims = claimsReader.read();
        if (!inviteAccess.canInviteMembers(slug, claims.userId())) {
            throw new ForbiddenException("Invite capability required");
        }
        holdHub(slug);
        var expiresAt = request.expiresInDays() == null
                ? null
                : Instant.now().plus(Duration.ofDays(request.expiresInDays()));
        var saved = inviteStore.add(CommunityInvite.builder().organizationId(slug).code(InviteCodes.next())
                .createdBy(claims.userId()).expiresAt(expiresAt).maxUses(request.maxUses()).useCount(0).build());
        return Invite.from(saved, claims.displayName());
    }

    @Transactional(readOnly = true)
    public List<Invite> list(String slug) {
        requireOwnHub(slug);
        var claims = claimsReader.read();
        if (!inviteAccess.canInviteMembers(slug, claims.userId())) {
            throw new ForbiddenException("Invite capability required");
        }
        var invites = inviteAccess.isOrganizer(slug, claims.userId())
                ? inviteStore.listNewestFirst(slug)
                : inviteStore.listNewestFirstCreatedBy(slug, claims.userId());
        var now = Instant.now();
        var active = invites.stream().filter(invite -> invite.isUsable(now)).toList();
        var names = creatorNames(slug, active);
        return active.stream().map(invite -> Invite.from(invite, names.get(invite.createdBy()))).toList();
    }

    @Transactional
    public void revoke(String slug, Long id) {
        requireOwnHub(slug);
        holdHub(slug);
        var claims = claimsReader.read();
        var invite = inviteStore.find(slug, id).orElseThrow(() -> new NotFoundException("Invite not found: " + id));
        if (!invite.createdBy().equals(claims.userId()) && !inviteAccess.isOrganizer(slug, claims.userId())) {
            throw new ForbiddenException("Only the link's creator or an organizer may revoke it");
        }
        inviteStore.update(invite.toBuilder().revokedAt(Instant.now()).build());
    }

    /**
     * Anonymous: the code is the key. The invite row is readable pre-scope (auth-lookup policy); everything else is
     * read under the Organization's own RLS scope, so a valid code deliberately reveals a private hub's card, or a
     * company's name, and nothing more.
     */
    public InvitePreview preview(String code, String communitySlug) {
        var live = liveInvites.require(code);
        return OrganizationScope.runAs(live.organization().id(),
                () -> live.organization().kind() == OrganizationKind.HUB
                        ? hubPreview(live)
                        : companyPreview(live, communitySlug));
    }

    private InvitePreview hubPreview(LiveInvite live) {
        var hub = hubCards.card(live.organization().id()).orElseThrow(LiveInvites::notFound);
        var badgeUrl = hub.badgeKey() == null ? null : mediaLinks.urlFor(hub.badgeKey());
        return InvitePreview.builder().id(hub.id()).address(hub.publicAddress()).name(hub.name()).tagline(hub.tagline())
                .memberCount(hub.memberCount()).badgeUrl(badgeUrl).accentColor(hub.accentColor())
                .inviterName(inviterName(live)).kind(OrganizationKind.HUB).build();
    }

    private InvitePreview companyPreview(LiveInvite live, String communitySlug) {
        var company = live.organization();
        var communityName = Optional.ofNullable(communitySlug)
                .flatMap(slug -> communities.nameOfActive(company.id(), slug)).orElse(null);
        return InvitePreview.builder().id(company.id()).name(company.name()).inviterName(inviterName(live))
                .kind(company.kind()).communityName(communityName).build();
    }

    /** Null once they have left, because the link then outlives their place in the Organization. */
    private String inviterName(LiveInvite live) {
        return userDirectory.byIds(live.organization().id(), List.of(live.invite().createdBy())).stream()
                .filter(user -> user.status() == UserDirectory.MemberStatus.PRESENT).findFirst()
                .map(UserDirectory.DirectoryUser::displayName).orElse(null);
    }

    private void requireOwnHub(String slug) {
        var current = organizations.current();
        if (!current.id().equals(slug)) {
            throw new NotFoundException("Hub not found: " + slug);
        }
        requireHub(current);
    }

    /** Asked again under the lock: no link is written or changed once the hub has become a company. */
    private void holdHub(String slug) {
        requireHub(registry.lockMembership(slug));
    }

    private static void requireHub(Organization organization) {
        if (organization.kind() != OrganizationKind.HUB) {
            throw new ConflictException("INVITES_HUB_ONLY", "Invite links exist only in self-serve communities");
        }
    }

    /**
     * Resolved through the org-scoped directory, which narrows identity_user to this hub, where user_id is unique. A
     * duplicate would be a directory defect, not a caller error, so it degrades to last-write-wins rather than
     * throwing; a member with no display name maps to null and renders as an unnamed creator. The hub's slug is its
     * organization id, and {@link #requireOwnHub} has already established that it is the caller's own.
     */
    private Map<String, String> creatorNames(String organizationId, List<CommunityInvite> invites) {
        var ids = invites.stream().map(CommunityInvite::createdBy).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        var names = new HashMap<String, String>();
        userDirectory.byIds(organizationId, ids).forEach(user -> names.put(user.userId(), user.displayName()));
        return names;
    }
}
