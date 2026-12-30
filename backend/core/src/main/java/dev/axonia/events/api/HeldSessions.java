package dev.axonia.events.api;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;

/** When sessions took place. One that nobody confirmed as held has no such date. */
public interface HeldSessions {

    Optional<Instant> earliestHeldAt(String organizationId, Collection<Long> sessionIds);
}
