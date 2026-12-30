package dev.axonia.events.adapter.out.persistence;

import java.sql.Connection;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.flywaydb.core.api.configuration.Configuration;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import db.cloud_history.V33__backfill_session_upcoming_release;
import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V33 is the half of spec Decision 1's switch that no other test can see. The producer now matches
 * {@code upcoming_release_at}, and every session row that existed before V32 added the column carries null, so without
 * this migration every session already scheduled at deploy time would quietly stop announcing itself. The suite creates
 * its own rows, always through {@code SessionCreation}, which stamps them - so nothing else in it would ever notice.
 *
 * <p>
 * Flyway has already run V33 at container start, against a table that did not yet hold these fixtures. Each test seeds
 * rows as they would have looked before the deploy and replays the real migration against them, on the test's own
 * transaction-bound connection, which is also what lets the daylight-saving case dictate the connection's
 * {@code TimeZone}.
 */
class UpcomingReleaseBackfillMigrationTest extends JdbcTestSupport {

    /** The migration picks its own cut-off from the wall clock, so fixtures are placed relative to the real one. */
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    private static final ZoneId ZURICH = ZoneId.of("Europe/Zurich");

    @Autowired
    private SessionRepository sessionRepository;

    @Autowired
    private SeriesRepository seriesRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aSessionWhoseNaturalInstantIsStillAheadIsStamped() {

        // given - the rule as if the row had been created at migration time: scheduledAt minus the lead days
        var scheduledAt = NOW.plus(40, ChronoUnit.DAYS);
        var sessionId = saveSession(communityId(3), scheduledAt, "SCHEDULED", null);

        // when
        runMigration("UTC");

        // then
        assertThat(upcomingReleaseAt(sessionId)).isEqualTo(scheduledAt.minus(3, ChronoUnit.DAYS));
    }

    /**
     * Decision 2's "visibly off": a session inside its own lead window has a natural instant already in the past, and a
     * notice arriving later than the lead time promises is not a notice. It stays null, exactly as a row created there
     * today would be.
     */
    @Test
    void aSessionInsideItsOwnLeadWindowStaysNull() {

        // given - scheduled tomorrow in a community that announces three days ahead
        var sessionId = saveSession(communityId(3), NOW.plus(1, ChronoUnit.DAYS), "SCHEDULED", null);

        // when
        runMigration("UTC");

        // then
        assertThat(upcomingReleaseAt(sessionId)).isNull();
    }

    @Test
    void aSessionAlreadyInThePastStaysNull() {

        // given
        var sessionId = saveSession(communityId(3), NOW.minus(10, ChronoUnit.DAYS), "HELD", null);

        // when
        runMigration("UTC");

        // then
        assertThat(upcomingReleaseAt(sessionId)).isNull();
    }

    /**
     * No status filter, deliberately. A future occurrence that happens to be skipped today would otherwise be
     * permanently silent the moment somebody unskips it, and every other status is harmless because the producer's own
     * query still filters {@code status = 'SCHEDULED'}.
     */
    @Test
    void aSkippedFutureSessionIsStampedToo() {

        // given
        var scheduledAt = NOW.plus(40, ChronoUnit.DAYS);
        var sessionId = saveSession(communityId(3), scheduledAt, "SKIPPED", null);

        // when
        runMigration("UTC");

        // then
        assertThat(upcomingReleaseAt(sessionId)).isEqualTo(scheduledAt.minus(3, ChronoUnit.DAYS));
    }

    @Test
    void eachSessionTakesTheLeadTimeOfItsOwnCommunity() {

        // given - the same instant under two communities that announce at different notice
        var scheduledAt = NOW.plus(40, ChronoUnit.DAYS);
        var promptId = saveSession(communityId(1), scheduledAt, "SCHEDULED", null);
        var earlyId = saveSession(communityId(10), scheduledAt, "SCHEDULED", null);

        // when
        runMigration("UTC");

        // then
        assertThat(upcomingReleaseAt(promptId)).isEqualTo(scheduledAt.minus(1, ChronoUnit.DAYS));
        assertThat(upcomingReleaseAt(earlyId)).isEqualTo(scheduledAt.minus(10, ChronoUnit.DAYS));
    }

    /**
     * The trap this migration exists to avoid. Postgres day arithmetic on a {@code timestamptz} is calendar days
     * resolved in the connection's own {@code TimeZone}, so {@code make_interval(days => 3)} would land an hour away
     * from {@code Instant.minus(3, DAYS)} for a session sitting just the far side of a spring-forward. That is not
     * cosmetic: rescheduling decides "the organizer never touched this" by comparing the stored value against a freshly
     * computed default, so a backfilled row an hour off would read as a deliberate choice forever.
     *
     * <p>
     * A test like this degrades silently rather than loudly - under {@code TimeZone = 'UTC'} the two arithmetics
     * coincide and the assertion passes while proving nothing, which would happen if the zone rule it relies on
     * disappeared from the tz database, or if {@code SET LOCAL} stopped applying because this class stopped being
     * transactional. So the distinction is asserted rather than assumed: the database is asked for the calendar answer
     * on the same connection, in the same transaction, and the test fails unless that answer genuinely differs from the
     * exact one. The boundary itself is read from the zone's own rules rather than hard-coded, and {@code scheduledAt}
     * sits two days after it so that {@code scheduledAt - 3 days} falls the other side.
     */
    @Test
    void theSubtractionIsExactTwentyFourHourDaysAcrossADaylightSavingBoundary() {

        // given
        var springForward = ZURICH.getRules().nextTransition(Instant.parse("2035-01-01T00:00:00Z")).getInstant();
        var scheduledAt = springForward.plus(2, ChronoUnit.DAYS).plus(9, ChronoUnit.HOURS);
        var sessionId = saveSession(communityId(3), scheduledAt, "SCHEDULED", null);

        // when
        runMigration(ZURICH.getId());

        // then - the two arithmetics really do disagree here, and the stored value is the exact one
        assertThat(calendarDaysBefore(scheduledAt, 3)).as("the daylight-saving distinction must be observable here")
                .isNotEqualTo(scheduledAt.minus(3, ChronoUnit.DAYS));
        assertThat(upcomingReleaseAt(sessionId)).isEqualTo(scheduledAt.minus(3, ChronoUnit.DAYS));
    }

    /**
     * The column is a decision, so a value already stored is never recomputed over - which also makes the migration
     * safe to replay.
     */
    @Test
    void anIntentAlreadyStoredIsLeftAlone() {

        // given - an intent nothing about the community's lead time would have produced
        var scheduledAt = NOW.plus(40, ChronoUnit.DAYS);
        var chosen = scheduledAt.minus(7, ChronoUnit.HOURS);
        var sessionId = saveSession(communityId(3), scheduledAt, "SCHEDULED", chosen);

        // when
        runMigration("UTC");
        runMigration("UTC");

        // then
        assertThat(upcomingReleaseAt(sessionId)).isEqualTo(chosen);
    }

    private Instant upcomingReleaseAt(Long sessionId) {

        return sessionRepository.findByOrganizationIdAndId("default", sessionId).orElseThrow().getUpcomingReleaseAt();
    }

    /** What the migration would have stored had it subtracted Postgres calendar days, asked of this connection. */
    private Instant calendarDaysBefore(Instant scheduledAt, int days) {

        return jdbc.queryForObject("SELECT ?::timestamptz - make_interval(days => ?)", Timestamp.class,
                OffsetDateTime.ofInstant(scheduledAt, ZoneOffset.UTC), days).toInstant();
    }

    private void runMigration(String timeZone) {

        jdbc.execute((ConnectionCallback<Void>) connection -> {
            try (var statement = connection.createStatement()) {
                statement.execute("SET LOCAL TIME ZONE '" + timeZone + "'");
            }
            new V33__backfill_session_upcoming_release().migrate(contextOf(connection));
            return null;
        });
    }

    private Context contextOf(Connection connection) {

        return new Context() {

            @Override
            public Configuration getConfiguration() {

                throw new UnsupportedOperationException("the migration reads no configuration");
            }

            @Override
            public Connection getConnection() {

                return connection;
            }
        };
    }

    private Long communityId(int leadDays) {

        jdbc.update("INSERT INTO community_kind (organization_id, label, created_at, updated_at, version) "
                + "VALUES ('default', 'GuildB', now(), now(), 0) ON CONFLICT DO NOTHING");
        var id = jdbc.queryForObject(
                "INSERT INTO communities (organization_id, slug, name, kind_id, description, status, created_at, updated_at, version) "
                        + "SELECT 'default','bf-' || nextval('communities_id_seq'),'B', k.id,'','ACTIVE', now(), now(), 0 "
                        + "FROM community_kind k WHERE k.organization_id='default' AND k.label='GuildB' RETURNING id",
                Long.class);
        jdbc.update("UPDATE communities SET session_upcoming_lead_days = ? WHERE id = ?", leadDays, id);
        return id;
    }

    private Long saveSession(Long communityId, Instant scheduledAt, String status, Instant upcomingReleaseAt) {

        var seriesId = seriesRepository.save(SeriesEntityMother.any().communityId(communityId)
                .startsOn(scheduledAt.atOffset(ZoneOffset.UTC).toLocalDate()).defaultStructure(List.of()).build())
                .getId();
        return sessionRepository
                .save(SessionEntity.builder().organizationId("default").seriesId(seriesId).communityId(communityId)
                        .status(status).scheduledAt(scheduledAt)
                        .occurrenceDate(scheduledAt.atOffset(ZoneOffset.UTC).toLocalDate())
                        .upcomingReleaseAt(upcomingReleaseAt).notes("").recordingUrl("").sections(List.of()).build())
                .getId();
    }
}
