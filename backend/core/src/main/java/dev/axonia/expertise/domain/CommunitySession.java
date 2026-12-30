package dev.axonia.expertise.domain;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * A session as the strands read it: when it falls and the zone of its series, null for a one-off, whether it was held,
 * whether it is over, and the raw tags of each of its talks.
 */
public record CommunitySession(long id, String title, Instant at, String seriesTimeZone, boolean held, boolean over,
        List<Set<String>> talks) {

    public CommunitySession {

        talks = List.copyOf(talks);
    }
}
