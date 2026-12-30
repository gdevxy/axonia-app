package dev.axonia.hub.domain;

import java.time.Instant;

/** An invite link as the management API exposes it. The shareable URL is composed by the frontend from the code. */
public record Invite(Long id, String code, String createdBy, String creatorName, Instant expiresAt, Integer maxUses,
        int useCount, Instant createdAt) {

    public static Invite from(CommunityInvite invite, String creatorName) {
        return new Invite(invite.id(), invite.code(), invite.createdBy(), creatorName, invite.expiresAt(),
                invite.maxUses(), invite.useCount(), invite.createdAt());
    }
}
