package dev.axonia.hub.application;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.CommunityInviteStore;
import lombok.RequiredArgsConstructor;

/** Ends every invite link of a hub at once, because somebody who was removed may still hold one. */
@Component
@RequiredArgsConstructor
public class InviteReset {

    private final CommunityInviteStore inviteStore;
    private final Clock clock;

    @Transactional
    public void revokeAll(String organizationId) {

        inviteStore.revokeAll(organizationId, clock.instant());
    }
}
