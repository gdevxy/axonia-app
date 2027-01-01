package dev.axonia.hub.application;

import java.time.Instant;

import dev.axonia.hub.domain.CommunityInvite;

/** A company's one link as its people copy it. */
public record InviteLink(String code, Instant expiresAt) {

    static InviteLink from(CommunityInvite invite) {
        return new InviteLink(invite.code(), invite.expiresAt());
    }
}
