package dev.axonia.hub.adapter.in.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import dev.axonia.community.api.CommunityMemberLeft;
import dev.axonia.community.api.CommunityProvisioning;
import dev.axonia.departure.api.Departures;
import dev.axonia.departure.api.MemberLetBackIn;
import dev.axonia.departure.api.MemberRemoved;
import dev.axonia.hub.application.HubKind;
import dev.axonia.hub.application.HubRegistry;
import dev.axonia.hub.application.InviteReset;
import lombok.RequiredArgsConstructor;

/**
 * Keeps a hub and its single community one: leaving the community IS leaving the hub, and coming back to the hub is
 * coming back to the community. Every listener joins the transaction that published its event, so membership row, role
 * binding, member count and invite links change together or not at all.
 */
@Component
@RequiredArgsConstructor
class HubMembershipCascadeListener {

    private final HubKind hubKind;
    private final HubRegistry hubRegistry;
    private final Departures departures;
    private final CommunityProvisioning communityProvisioning;
    private final InviteReset inviteReset;

    /** The membership row is gone when this arrives, so the count always drops with it. */
    @EventListener
    void on(CommunityMemberLeft event) {
        if (hubKind.isHub(event.organizationId())) {
            if (event.voluntary()) {
                departures.leave(event.organizationId(), event.userId());
            } else {
                departures.leaveForErasure(event.organizationId(), event.userId());
            }
            hubRegistry.decrementMemberCount(event.organizationId());
        }
    }

    @EventListener
    void on(MemberRemoved event) {
        if (event.resetInvites()) {
            inviteReset.revokeAll(event.organizationId());
        }
    }

    @EventListener
    void on(MemberLetBackIn event) {
        if (hubKind.isHub(event.organizationId())
                && communityProvisioning.enrollJoiner(event.organizationId(), event.subject())) {
            hubRegistry.incrementMemberCount(event.organizationId());
        }
    }
}
