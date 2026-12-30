package dev.axonia.events.adapter.out.persistence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V61's backfill is the half of "an occurrence with no time says so" that no other test can see. Every row this suite
 * creates goes through {@code SessionCreation}, which states the fact outright, so nothing else would ever notice a
 * backfill that read the wrong clock.
 *
 * <p>
 * Flyway ran V61 at container start, against a table that did not yet hold these fixtures, so each test seeds rows as
 * they would have looked the moment {@code ADD COLUMN ... DEFAULT true} landed and replays the migration's own
 * {@code UPDATE} against them. That statement is read out of the migration file rather than restated here: a copy would
 * let the shipped expression and the tested one drift apart, which is the one failure this test exists to catch.
 *
 * <p>
 * The {@code Europe/Paris} case is what carries the proof. For a UTC series {@code AT TIME ZONE 'UTC'} is a no-op, so
 * an expression reading the instant's UTC clock rather than the series' passes anyway. Paris in August is UTC+2 and
 * midnight there is {@code 22:00Z}: only an expression resolving the wall clock in the owning series' zone answers
 * {@code false} for it.
 */
class HasTimeBackfillTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V61__session_has_time.sql";

    /** Fixtures are stamped explicitly rather than by the database clock, per this repository's timestamp rule. */
    private static final Instant SEEDED_AT = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private JdbcClient jdbc;

    private Long communityId;

    @BeforeEach
    void seedCommunity() {

        var kindId = jdbc.sql("""
                INSERT INTO community_kind (organization_id, label, created_at, updated_at, version)
                VALUES ('default', 'HasTime' || nextval('community_kind_id_seq'), :at, :at, 0)
                RETURNING id
                """).param("at", utc(SEEDED_AT)).query(Long.class).single();
        communityId = jdbc.sql("""
                INSERT INTO communities (organization_id, slug, name, kind_id, description, status,
                                         created_at, updated_at, version)
                VALUES ('default', 'has-time-' || nextval('communities_id_seq'), 'Backfill', :kindId, '', 'ACTIVE',
                        :at, :at, 0)
                RETURNING id
                """).param("kindId", kindId).param("at", utc(SEEDED_AT)).query(Long.class).single();
    }

    @Test
    @DisplayName("an occurrence at midnight in a UTC series is backfilled untimed")
    void utcMidnightIsUntimed() {

        var seriesId = insertSeries("UTC");
        var sessionId = insertSession(seriesId, "2026-08-13T00:00:00Z");

        replayBackfill();

        assertThat(hasTime(sessionId)).isFalse();
    }

    @Test
    @DisplayName("an occurrence at midnight in a Paris series is backfilled untimed, though it is 22:00Z")
    void zonedMidnightIsUntimed() {

        var seriesId = insertSeries("Europe/Paris");
        var sessionId = insertSession(seriesId, "2026-08-12T22:00:00Z");

        replayBackfill();

        assertThat(hasTime(sessionId)).isFalse();
    }

    @Test
    @DisplayName("an occurrence at a real hour keeps its time")
    void realHourKeepsItsTime() {

        var seriesId = insertSeries("Europe/Paris");
        var sessionId = insertSession(seriesId, "2026-08-13T15:00:00Z");

        replayBackfill();

        assertThat(hasTime(sessionId)).isTrue();
    }

    /**
     * Midnight UTC, and timed all the same: this row belongs to no series, so there is no zone for it to be midnight in
     * and no organizer who left a preferred time unset. The join is what keeps it out of the backfill.
     */
    @Test
    @DisplayName("a one-off has no series to be untimed in, so it keeps its time")
    void oneOffKeepsItsTime() {

        var sessionId = insertSession(null, "2026-08-13T00:00:00Z");

        replayBackfill();

        assertThat(hasTime(sessionId)).isTrue();
    }

    /**
     * V61 drops the default it added, so the fact has to be stated on every future write rather than defaulted into.
     * Nothing else in the suite would notice a later migration re-adding one: every row would silently become timed by
     * omission, which is the very inference this column exists to end. {@code single()} also proves the column is there
     * at all.
     */
    @Test
    @DisplayName("the column carries no default, so no write can omit the fact")
    void theColumnCarriesNoDefault() {

        var hasNoDefault = jdbc.sql("""
                SELECT column_default IS NULL FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'community_session' AND column_name = 'has_time'
                """).query(Boolean.class).single();

        assertThat(hasNoDefault).isTrue();
    }

    /** Every row starts out as {@code ADD COLUMN ... DEFAULT true} left it, so only the backfill can turn one false. */
    private Long insertSession(Long seriesId, String scheduledAt) {

        var instant = Instant.parse(scheduledAt);
        var occurrenceDate = seriesId == null ? null : instant.atOffset(ZoneOffset.UTC).toLocalDate();
        return jdbc.sql("""
                INSERT INTO community_session (organization_id, series_id, community_id, status, scheduled_at,
                                               occurrence_date, notes, recording_url, has_time,
                                               created_at, updated_at, version)
                VALUES ('default', :seriesId, :communityId, 'SCHEDULED', :scheduledAt, :occurrenceDate, '', '', true,
                        :at, :at, 0)
                RETURNING id
                """).param("seriesId", seriesId).param("communityId", communityId).param("scheduledAt", utc(instant))
                .param("occurrenceDate", occurrenceDate).param("at", utc(SEEDED_AT)).query(Long.class).single();
    }

    private Long insertSeries(String timeZone) {

        return jdbc.sql("""
                INSERT INTO event_series (organization_id, community_id, title, cadence_count, cadence_unit,
                                          status, starts_on, time_zone, created_at, updated_at, version)
                VALUES ('default', :communityId, 'Backfill', 1, 'WEEK', 'ACTIVE', DATE '2026-08-01', :timeZone,
                        :at, :at, 0)
                RETURNING id
                """).param("communityId", communityId).param("timeZone", timeZone).param("at", utc(SEEDED_AT))
                .query(Long.class).single();
    }

    private boolean hasTime(Long sessionId) {

        return jdbc.sql("SELECT has_time FROM community_session WHERE id = :id").param("id", sessionId)
                .query(Boolean.class).single();
    }

    /** The migration's own backfill, replayed against rows Flyway never saw. */
    private void replayBackfill() {

        backfillStatements().forEach(statement -> jdbc.sql(statement).update());
    }

    private List<String> backfillStatements() {

        var statements = Arrays.stream(migrationSql().split(";")).map(HasTimeBackfillTest::withoutComments)
                .map(String::trim).filter(statement -> statement.startsWith("UPDATE")).toList();
        assertThat(statements).as("V61 must carry exactly one backfill statement for this test to be replaying it")
                .hasSize(1);
        return statements;
    }

    private String migrationSql() {

        try {
            return new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("V61 is not on the classpath", e);
        }
    }

    private static String withoutComments(String statement) {

        return statement.lines().filter(line -> !line.strip().startsWith("--")).collect(Collectors.joining("\n"));
    }

    private static OffsetDateTime utc(Instant instant) {

        return instant.atOffset(ZoneOffset.UTC);
    }
}
