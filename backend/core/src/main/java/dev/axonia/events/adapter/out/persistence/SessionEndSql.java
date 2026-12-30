package dev.axonia.events.adapter.out.persistence;

/**
 * When a session is over, stated once in SQL against a session aliased {@code cs}: a timed one once its duration has
 * run (at its start when it has none), an untimed one at the end of its date in its own zone, or its series' zone.
 */
public final class SessionEndSql {

    /** The session's governing clock as {@code SessionFacts} resolves it: its own zone, its series', then UTC. */
    public static final String ZONE = """
            COALESCE(NULLIF(btrim(cs.time_zone), ''),
                     (SELECT NULLIF(btrim(zone_series.time_zone), '') FROM event_series zone_series
                      WHERE zone_series.id = cs.series_id),
                     'UTC')""";

    private static final String ENDS_AT = """
            CASE WHEN cs.has_time
                 THEN cs.scheduled_at + make_interval(mins => coalesce(cs.duration_minutes, 0))
                 ELSE ((cs.scheduled_at AT TIME ZONE {zone})::date + 1)::timestamp AT TIME ZONE {zone}
            END""".replace("{zone}", ZONE);

    /** Holds once the session is over at {@code :now}; a session starting at that very instant is not. */
    public static final String OVER = "(cs.scheduled_at < :now AND " + ENDS_AT + " <= :now)";

    private SessionEndSql() {
    }
}
