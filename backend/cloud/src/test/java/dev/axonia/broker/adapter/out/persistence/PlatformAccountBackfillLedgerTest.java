package dev.axonia.broker.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.zaxxer.hikari.HikariDataSource;

import dev.axonia.JdbcTestSupport;
import dev.axonia.broker.application.port.out.BackfillLedger.Outcome;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;

/**
 * {@link PlatformAccountBackfillLedger} against real Postgres: the backfill runs until it has once completed, a failed
 * run records nothing, a run leased elsewhere is left to finish, an expired lease is reclaimed, and a run overtaken by
 * that reclaim says so.
 */
public class PlatformAccountBackfillLedgerTest extends JdbcTestSupport {

    private static final Instant NOW = Instant.parse("2026-09-23T06:00:00Z");

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    @Qualifier("hikariDataSource")
    private HikariDataSource pool;

    private final AtomicInteger runs = new AtomicInteger();

    @Test
    void aFirstRunDoesTheWorkAndRecordsWhenItCompleted() {

        // when
        var outcome = sut().runOnce(runs::incrementAndGet);

        // then
        assertThat(outcome).isEqualTo(Outcome.COMPLETED);
        assertThat(runs).hasValue(1);
        assertThat(completedAt()).isEqualTo(Timestamp.from(NOW));
    }

    @Test
    void everyRunAfterACompletedOneSkipsTheWork() {

        // given
        sut().runOnce(runs::incrementAndGet);

        // when
        var outcome = sut().runOnce(runs::incrementAndGet);

        // then
        assertThat(outcome).isEqualTo(Outcome.ALREADY_COMPLETED);
        assertThat(runs).hasValue(1);
    }

    @Test
    void aFailedRunRecordsNothingAndGivesItsLeaseBackForTheNextStart() {

        // given
        var failing = sut();
        assertThatThrownBy(() -> failing.runOnce(() -> {
            throw new IllegalStateException("Keycloak unreachable");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(completions()).isZero();

        // when
        var retry = sut().runOnce(runs::incrementAndGet);

        // then
        assertThat(retry).isEqualTo(Outcome.COMPLETED);
        assertThat(runs).hasValue(1);
    }

    /** Replicas starting together: the one that finds a live lease leaves the run to the one that holds it. */
    @Test
    void aRunLeasedByAnotherInstanceIsLeftToIt() {

        // given
        lease(NOW.minus(PlatformAccountBackfillLedger.LEASE).plusSeconds(1));

        // when
        var outcome = sut().runOnce(runs::incrementAndGet);

        // then
        assertThat(outcome).isEqualTo(Outcome.RUNNING_ELSEWHERE);
        assertThat(runs).hasValue(0);
        assertThat(completedAt()).isNull();
    }

    /** An instance that died mid-run gave nothing back, so its lease is reclaimed once it has run out. */
    @Test
    void anExpiredLeaseIsReclaimed() {

        // given
        lease(NOW.minus(PlatformAccountBackfillLedger.LEASE));

        // when
        var outcome = sut().runOnce(runs::incrementAndGet);

        // then
        assertThat(outcome).isEqualTo(Outcome.COMPLETED);
        assertThat(runs).hasValue(1);
        assertThat(completedAt()).isEqualTo(Timestamp.from(NOW));
    }

    @Test
    void aCompletedRunNeverRunsAgainHoweverOldItsLease() {

        // given
        jdbc.update("INSERT INTO platform_account_backfill (id, started_at, completed_at) VALUES (true, :at, :at)",
                Map.of("at", Timestamp.from(NOW.minus(Duration.ofDays(30)))));

        // when
        var outcome = sut().runOnce(runs::incrementAndGet);

        // then
        assertThat(outcome).isEqualTo(Outcome.ALREADY_COMPLETED);
        assertThat(runs).hasValue(0);
    }

    /** A walk that outlived its lease and was overtaken says so instead of claiming a completion it did not record. */
    @Test
    void aRunWhoseLeaseWasReclaimedMeanwhileReportsItRatherThanACompletion() {

        // when
        var outcome = sut().runOnce(() -> jdbc.update("UPDATE platform_account_backfill SET started_at = :reclaimedAt",
                Map.of("reclaimedAt", Timestamp.from(NOW.plusSeconds(1)))));

        // then
        assertThat(outcome).isEqualTo(Outcome.LEASE_LOST);
        assertThat(completedAt()).isNull();
    }

    @Test
    void aFailureToGiveTheLeaseBackDoesNotHideWhyTheRunFailed() {

        // given
        var failingRelease = spy(jdbc);
        doThrow(new DataAccessResourceFailureException("connection lost")).when(failingRelease)
                .update(contains("DELETE FROM platform_account_backfill"), any(SqlParameterSource.class));
        var sut = new PlatformAccountBackfillLedger(failingRelease, Clock.fixed(NOW, ZoneOffset.UTC));

        // when
        var actual = catchThrowable(() -> sut.runOnce(() -> {
            throw new IllegalStateException("Keycloak unreachable");
        }));

        // then
        assertThat(actual).isInstanceOf(IllegalStateException.class).hasMessage("Keycloak unreachable");
        assertThat(actual.getSuppressed()).singleElement().isInstanceOf(DataAccessResourceFailureException.class);
    }

    /**
     * The claim is statements, not a held session: while the work walks Keycloak, the ledger has no pooled connection
     * checked out. Outside the slice's test transaction, which would otherwise be the one connection in use.
     */
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void noPooledConnectionIsHeldWhileTheWorkRuns() {

        // given
        var busyDuringWork = new AtomicInteger(-1);

        try {
            // when
            sut().runOnce(() -> busyDuringWork.set(pool.getHikariPoolMXBean().getActiveConnections()));

            // then
            assertThat(busyDuringWork).hasValue(0);
            assertThat(completedAt()).isEqualTo(Timestamp.from(NOW));
        } finally {
            jdbc.update("DELETE FROM platform_account_backfill", Map.of());
        }
    }

    private PlatformAccountBackfillLedger sut() {

        return new PlatformAccountBackfillLedger(jdbc, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void lease(Instant startedAt) {

        jdbc.update("INSERT INTO platform_account_backfill (id, started_at) VALUES (true, :startedAt)",
                Map.of("startedAt", Timestamp.from(startedAt)));
    }

    private Timestamp completedAt() {

        return jdbc.queryForObject("SELECT completed_at FROM platform_account_backfill", Map.of(), Timestamp.class);
    }

    private long completions() {

        return jdbc.queryForObject("SELECT count(*) FROM platform_account_backfill", Map.of(), Long.class);
    }
}
