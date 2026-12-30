package dev.axonia.events.api;

import java.time.Instant;
import java.util.List;

/**
 * Who presented a slot, on what, and when: {@code presentedAt} is the date its session was held, or the date the slot
 * was recorded while nobody has confirmed the session took place.
 */
public record SlotPresented(Long slotId, Long communityId, List<String> presenterUserIds, List<String> tags,
        Instant presentedAt) {
}
