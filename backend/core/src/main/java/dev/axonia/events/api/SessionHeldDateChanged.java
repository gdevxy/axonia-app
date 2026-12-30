package dev.axonia.events.api;

import java.time.Instant;
import java.util.List;

/** A session was confirmed as held, or one already held moved to another date, along with the slots it carries. */
public record SessionHeldDateChanged(Long sessionId, Long communityId, Instant heldAt, List<Long> slotIds) {

    public SessionHeldDateChanged {

        slotIds = List.copyOf(slotIds);
    }
}
