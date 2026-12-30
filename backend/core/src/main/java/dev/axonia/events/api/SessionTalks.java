package dev.axonia.events.api;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * One session a community held or still has stored as scheduled, reduced to the tags of its talks. {@code title} is the
 * session's own, null when it has none. {@code seriesTimeZone} means what it does on {@link ScheduleEntry}.
 * {@code over} says whether it had ended at the instant asked for, by the rule the lobby follows. A talk without tags
 * is an empty set.
 */
public record SessionTalks(long sessionId, String title, Instant scheduledAt, String seriesTimeZone, boolean held,
        boolean over, List<Set<String>> talks) {

    public SessionTalks {

        talks = List.copyOf(talks);
    }
}
