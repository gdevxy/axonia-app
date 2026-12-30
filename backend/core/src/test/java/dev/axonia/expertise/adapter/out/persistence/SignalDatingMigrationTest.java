package dev.axonia.expertise.adapter.out.persistence;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import dev.axonia.DedicatedPostgresContainer;
import dev.axonia.MigrationChain;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V154 on signals dated by their import: a held session's talks and artifacts move to the day it was held, in every
 * organization, and running its statements again, or after the correction once made by hand, changes nothing.
 */
class SignalDatingMigrationTest {

    private static final Instant HELD = Instant.parse("2024-03-14T17:00:00Z");
    private static final Instant HELD_EARLIER = Instant.parse("2023-06-08T16:00:00Z");
    private static final Instant CREATED = Instant.parse("2026-10-01T09:00:00Z");
    private static final Instant IMPORTED = Instant.parse("2026-10-02T09:00:00Z");
    private static final Instant EDITED = Instant.parse("2026-11-20T09:00:00Z");
    private static final Instant UPCOMING = Instant.parse("2099-01-01T09:00:00Z");

    private static DedicatedPostgresContainer pg;
    private static JdbcTemplate jdbc;

    private static final Map<String, Fixture> FIXTURES = new LinkedHashMap<>();

    private record Fixture(long heldSlot, long correctedSlot, long plannedSlot, long futureDatedSlot, long silentSlot,
            long attached, long cameFrom, long twiceLinked, long unheld, long unlinked) {
    }

    @BeforeAll
    static void migrateAroundImportDatedSignals() {

        pg = new DedicatedPostgresContainer();
        pg.start();
        jdbc = new JdbcTemplate(new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword()));
        MigrationChain.SELF_HOSTED.upTo(pg, "153").migrate();
        for (var org : List.of("acme", "globex")) {
            FIXTURES.put(org, seed(org));
        }
        MigrationChain.SELF_HOSTED.on(pg).migrate();
    }

    @AfterAll
    static void stop() {

        pg.stop();
    }

    @Test
    void aHeldSessionsTalkMovesToTheDayItWasHeld() {

        FIXTURES.forEach((org, fixture) -> {
            assertThat(dateOf(org, "SLOT", fixture.heldSlot())).as(org).isEqualTo(HELD);
            assertThat(dateOf(org, "SLOT", fixture.correctedSlot())).as(org).isEqualTo(HELD);
        });
    }

    @Test
    void aTalkNobodyHeldIsDatedByWhenItWasRecordedAndNeverAhead() {

        FIXTURES.forEach((org, fixture) -> {
            assertThat(dateOf(org, "SLOT", fixture.plannedSlot())).as(org).isEqualTo(IMPORTED);
            assertThat(recordedAt(fixture.plannedSlot())).as(org).isEqualTo(IMPORTED);
            assertThat(dateOf(org, "SLOT", fixture.futureDatedSlot())).as(org).isEqualTo(EDITED);
            assertThat(recordedAt(fixture.silentSlot())).as(org).isEqualTo(CREATED);
        });
    }

    @Test
    void anArtifactIsDatedByItsEarliestHeldSessionOrItsOwnCreation() {

        FIXTURES.forEach((org, fixture) -> {
            assertThat(dateOf(org, "ARTIFACT", fixture.attached())).as(org).isEqualTo(HELD);
            assertThat(dateOf(org, "ARTIFACT", fixture.cameFrom())).as(org).isEqualTo(HELD);
            assertThat(dateOf(org, "ARTIFACT", fixture.twiceLinked())).as(org).isEqualTo(HELD_EARLIER);
            assertThat(dateOf(org, "ARTIFACT", fixture.unheld())).as(org).isEqualTo(CREATED);
            assertThat(dateOf(org, "ARTIFACT", fixture.unlinked())).as(org).isEqualTo(CREATED);
        });
    }

    @Test
    void runningItAgainChangesNothing() throws Exception {

        var before = everyDate();

        jdbc.execute(new ClassPathResource("db/migration/V154__expertise_signals_dated_by_activity.sql")
                .getContentAsString(StandardCharsets.UTF_8));

        assertThat(everyDate()).isEqualTo(before);
    }

    private static List<Map<String, Object>> everyDate() {

        return jdbc.queryForList("SELECT 'signal' AS kind, id, occurred_at AS dated FROM expertise_signal "
                + "UNION ALL SELECT 'slot', id, recorded_at FROM event_slot ORDER BY kind, id");
    }

    private static Fixture seed(String org) {

        var kind = insert("INSERT INTO community_kind (organization_id, label, created_at, updated_at, version) "
                + "VALUES (?, 'Guild', now(), now(), 0) RETURNING id", org);
        var community = insert("INSERT INTO communities (organization_id, slug, name, kind_id, description, status, "
                + "created_at, updated_at, version) VALUES (?, 'guild', 'Guild', ?, '', 'ACTIVE', now(), now(), 0) "
                + "RETURNING id", org, kind);
        var sectionType = insert(
                "INSERT INTO event_section_type (organization_id, label, expects_presenter, "
                        + "created_at, updated_at, version) VALUES (?, 'Talks', true, now(), now(), 0) RETURNING id",
                org);
        var type = insert("INSERT INTO artifact_type (organization_id, label, created_at, updated_at, version) "
                + "VALUES (?, 'Slides', now(), now(), 0) RETURNING id", org);
        var seeds = new Seeds(org, community, sectionType, type);

        var held = seeds.session("HELD", HELD);
        var heldEarlier = seeds.session("HELD", HELD_EARLIER);
        var planned = seeds.session("SCHEDULED", UPCOMING);

        var attached = seeds.artifact(null);
        seeds.attach(attached, held);
        var twiceLinked = seeds.artifact(held);
        seeds.attach(twiceLinked, heldEarlier);
        var unheld = seeds.artifact(null);
        seeds.attach(unheld, planned);

        var silent = seeds.slot(planned, 2);
        return new Fixture(seeds.signalledSlot(held, 0, EDITED), seeds.signalledSlot(held, 1, HELD),
                seeds.signalledSlot(planned, 0, IMPORTED), seeds.signalledSlot(planned, 1, UPCOMING), silent, attached,
                seeds.artifact(held), twiceLinked, unheld, seeds.artifact(null));
    }

    private record Seeds(String org, long community, long sectionType, long artifactType) {

        long session(String status, Instant scheduledAt) {

            var session = insert(
                    "INSERT INTO community_session (organization_id, community_id, status, scheduled_at, has_time, "
                            + "notes, recording_url, created_at, updated_at, version) "
                            + "VALUES (?, ?, ?, ?, true, '', '', ?, ?, 0) RETURNING id",
                    org, community, status, Timestamp.from(scheduledAt), Timestamp.from(CREATED),
                    Timestamp.from(EDITED));
            insert("INSERT INTO event_section (session_id, position, section_type_id) VALUES (?, 0, ?) RETURNING id",
                    session, sectionType);
            return session;
        }

        long slot(long session, int position) {

            return insert(
                    "INSERT INTO event_slot (section_id, position, title, duration_minutes) "
                            + "SELECT id, ?, 'Talk', 15 FROM event_section WHERE session_id = ? RETURNING id",
                    position, session);
        }

        long signalledSlot(long session, int position, Instant occurredAt) {

            var slot = slot(session, position);
            signal("PRESENTED", "SLOT", slot, occurredAt);
            return slot;
        }

        long artifact(Long provenanceSession) {

            var artifact = insert(
                    "INSERT INTO artifact (organization_id, community_id, type_id, title, description, url, "
                            + "contributor_user_id, provenance_session_id, status, search_document, created_at, "
                            + "updated_at, version) VALUES (?, ?, ?, 'A', '', 'https://a.test', 'alice', ?, 'ACTIVE', "
                            + "'a', ?, ?, 0) RETURNING id",
                    org, community, artifactType, provenanceSession, Timestamp.from(CREATED), Timestamp.from(EDITED));
            signal("CONTRIBUTED", "ARTIFACT", artifact, EDITED);
            return artifact;
        }

        void attach(long artifact, long session) {

            insert("INSERT INTO artifact_attachment (organization_id, artifact_id, session_id, attached_by_user_id, "
                    + "created_at, updated_at, version) VALUES (?, ?, ?, 'alice', now(), now(), 0) RETURNING id", org,
                    artifact, session);
        }

        void signal(String signalType, String sourceType, long source, Instant occurredAt) {

            insert("INSERT INTO expertise_signal (organization_id, community_id, user_id, tag, signal_type, "
                    + "source_type, source_id, occurred_at) VALUES (?, ?, 'alice', 'kafka', ?, ?, ?, ?) RETURNING id",
                    org, community, signalType, sourceType, source, Timestamp.from(occurredAt));
        }
    }

    private static long insert(String sql, Object... args) {

        return jdbc.queryForObject(sql, Long.class, args);
    }

    private static Instant dateOf(String org, String sourceType, long sourceId) {

        return jdbc
                .queryForObject("SELECT occurred_at FROM expertise_signal WHERE organization_id = ? "
                        + "AND source_type = ? AND source_id = ?", Timestamp.class, org, sourceType, sourceId)
                .toInstant();
    }

    private static Instant recordedAt(long slot) {

        return jdbc.queryForObject("SELECT recorded_at FROM event_slot WHERE id = ?", Timestamp.class, slot)
                .toInstant();
    }
}
