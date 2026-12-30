package dev.axonia.events.domain;

import java.time.Instant;

/**
 * Where a slot lives and when it counts as presented. Groups the coordinates {@code SlotEventPublisher} needs.
 */
public record SlotEventCoords(String organizationId, Long communityId, Long slotId, Instant presentedAt) {

    public static SlotEventCoords of(SessionRecord session, SlotRecord slot) {

        return new SlotEventCoords(session.getOrganizationId(), session.getCommunityId(), slot.getId(),
                session.isHeld() ? session.getScheduledAt() : slot.getRecordedAt());
    }
}
