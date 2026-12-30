package dev.axonia.broker.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.broker.application.port.out.BackfillLedger;
import lombok.RequiredArgsConstructor;

/**
 * Makes the platform account backfill a one-off across every replica and every start (V110's
 * {@code platform_account_backfill}, leased since V111).
 *
 * <p>
 * A run claims the single row with one conditional write, and its {@code started_at} is a lease of {@link #LEASE}:
 * replicas starting together run it once between them, because whoever finds a live lease skips. Completion is written
 * only after the work returns. A run that throws gives its lease back, so the next start retries; a run whose instance
 * dies keeps it until it expires, and a start after that reclaims it. Each statement is its own autocommit, so no
 * pooled connection is held across the Keycloak walk. The work must not run inside a transaction either: it enters a
 * {@code SubjectScope} per person, which only a freshly acquired connection honours.
 *
 * <p>
 * A walk that outlives its lease can be joined by a second one. Both only record what is absent, so the cost is
 * duplicate reads, not duplicate accounts. The first then finds its lease gone and reports {@link Outcome#LEASE_LOST}
 * rather than a completion it did not record.
 */
@Component
@RequiredArgsConstructor
public class PlatformAccountBackfillLedger implements BackfillLedger {

    static final Duration LEASE = Duration.ofMinutes(15);

    private static final String CLAIM = """
            INSERT INTO platform_account_backfill (id, started_at) VALUES (true, :startedAt)
            ON CONFLICT (id) DO UPDATE SET started_at = EXCLUDED.started_at
            WHERE platform_account_backfill.completed_at IS NULL
              AND platform_account_backfill.started_at <= :expiredBy
            """;

    private static final String COMPLETE = """
            UPDATE platform_account_backfill SET completed_at = :completedAt WHERE started_at = :startedAt
            """;

    private static final String RELEASE = """
            DELETE FROM platform_account_backfill WHERE started_at = :startedAt AND completed_at IS NULL
            """;

    private static final String COMPLETED = """
            SELECT EXISTS (SELECT 1 FROM platform_account_backfill WHERE completed_at IS NOT NULL)
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    @Override
    public Outcome runOnce(Runnable work) {

        var startedAt = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        if (!claim(startedAt)) {
            return completed() ? Outcome.ALREADY_COMPLETED : Outcome.RUNNING_ELSEWHERE;
        }
        try {
            work.run();
        } catch (RuntimeException failure) {
            release(startedAt, failure);
            throw failure;
        }
        var completed = jdbc.update(COMPLETE,
                lease(startedAt).addValue("completedAt", Timestamp.from(clock.instant()))) == 1;
        return completed ? Outcome.COMPLETED : Outcome.LEASE_LOST;
    }

    /** The work's failure is the one worth reporting, so a failure to give the lease back rides along with it. */
    private void release(Instant startedAt, RuntimeException failure) {

        try {
            jdbc.update(RELEASE, lease(startedAt));
        } catch (RuntimeException releaseFailure) {
            failure.addSuppressed(releaseFailure);
        }
    }

    private boolean claim(Instant startedAt) {

        return jdbc.update(CLAIM, lease(startedAt).addValue("expiredBy", Timestamp.from(startedAt.minus(LEASE)))) == 1;
    }

    private boolean completed() {

        return Boolean.TRUE.equals(jdbc.queryForObject(COMPLETED, new MapSqlParameterSource(), Boolean.class));
    }

    private static MapSqlParameterSource lease(Instant startedAt) {

        return new MapSqlParameterSource("startedAt", Timestamp.from(startedAt));
    }
}
