package dev.axonia.events.api;

import java.time.Instant;
import java.util.List;

/** Every talk of a community by session, for a module that reads what the community talks about over time. */
public interface TalkHistory {

    /**
     * Held and scheduled sessions, earliest first; cancelled and skipped ones are left out. A place nobody took is no
     * talk: before a session is held a talk needs a presenter, afterwards a title or a topic is enough, since an
     * imported talk may not know who gave it.
     */
    List<SessionTalks> sessionsOf(String organizationId, long communityId, Instant now);
}
