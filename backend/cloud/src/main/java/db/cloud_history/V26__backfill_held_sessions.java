package db.cloud_history;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * Every session already in the past was "held" only by the clock's opinion, from before {@code HELD} became a stored
 * fact (see V25). Record that opinion once, as of its own scheduled instant, and leave the wrap-up unreleased so no
 * historical session ever mails anybody. Flyway instantiates this migration itself, so the cut-off instant cannot come
 * from an injected {@code Clock} bean; it is chosen here in Java, once, rather than left to the database's
 * {@code now()} - the one sanctioned exception to this codebase's rule against database-driven timestamps.
 */
public class V26__backfill_held_sessions extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws SQLException {

        try (var statement = context.getConnection().prepareStatement("""
                UPDATE public.community_session
                   SET status = 'HELD', closed_at = scheduled_at
                 WHERE status = 'SCHEDULED' AND scheduled_at < ?
                """)) {
            statement.setTimestamp(1, Timestamp.from(Instant.now(Clock.systemUTC())));
            statement.executeUpdate();
        }
    }
}
