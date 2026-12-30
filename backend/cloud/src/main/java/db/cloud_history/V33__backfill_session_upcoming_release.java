package db.cloud_history;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * V32 gave {@code community_session} an upcoming-notice release intent, and every row that existed before it carries
 * null. The producer now matches that column instead of deriving the instant from the community's lead time, so without
 * this every session already scheduled at deploy time would silently stop announcing itself - the one thing spec
 * Decision 2 promises will not happen ("a session created in good time behaves precisely as it does today"). Apply
 * Decision 2's rule to those rows once, exactly as if each had been created at this instant.
 *
 * <p>
 * No status filter, on purpose. Restricting to {@code SCHEDULED} would leave a future occurrence that happens to be
 * skipped today permanently silent once it is unskipped, and rows in any other status are harmless because the
 * producer's own query still filters {@code status = 'SCHEDULED'}. An intent already stored is never overwritten: the
 * column is a decision, and this migration only fills in the ones nobody has made yet.
 *
 * <p>
 * {@code make_interval(hours => days * 24)}, not {@code make_interval(days => days)}. Postgres day arithmetic on a
 * {@code timestamptz} is calendar days, resolved in whatever {@code TimeZone} the connection happens to carry, so it
 * lands an hour away from exact across a DST boundary; an hours interval is absolute time. That matches
 * {@code SessionCreation}'s {@code Instant.minus(days, ChronoUnit.DAYS)} exactly, which matters beyond cosmetics:
 * rescheduling decides "the organizer never touched this intent" by comparing the stored value against a recomputed
 * default, and a backfilled row an hour off would be misread as a deliberate choice forever.
 *
 * <p>
 * Flyway instantiates this migration itself, so the cut-off instant cannot come from an injected {@code Clock} bean; as
 * in {@link V26__backfill_held_sessions} it is chosen here in Java, once, rather than left to the database's
 * {@code now()} - the one sanctioned exception to this codebase's rule against database-driven timestamps.
 */
public class V33__backfill_session_upcoming_release extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws SQLException {

        try (var statement = context.getConnection().prepareStatement("""
                UPDATE public.community_session s
                   SET upcoming_release_at = s.scheduled_at
                                           - make_interval(hours => c.session_upcoming_lead_days * 24)
                  FROM public.communities c
                 WHERE c.id = s.community_id
                   AND c.organization_id = s.organization_id
                   AND s.upcoming_release_at IS NULL
                   AND s.scheduled_at - make_interval(hours => c.session_upcoming_lead_days * 24) > ?
                """)) {
            // An OffsetDateTime, not a java.sql.Timestamp: the driver sends it as an absolute instant rather than a
            // local wall-clock reading the server re-interprets in whatever TimeZone the connection carries.
            statement.setObject(1, OffsetDateTime.ofInstant(Instant.now(Clock.systemUTC()), ZoneOffset.UTC));
            statement.executeUpdate();
        }
    }
}
