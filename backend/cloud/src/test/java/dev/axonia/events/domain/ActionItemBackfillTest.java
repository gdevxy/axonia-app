package dev.axonia.events.domain;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.axonia.CloudMigrationChain;
import dev.axonia.DedicatedPostgresContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V105 and V106 are replayed against the schema they were written for, on this class's own Postgres: Flyway migrates to
 * V104, the legacy {@code ACTION} topics are seeded while {@code topic} still carries the three columns V106 drops, and
 * only then do the remaining migrations run. The earlier shape of this test re-added those columns to the shared
 * container's {@code topic} table inside a rolled-back transaction, which holds an ACCESS EXCLUSIVE lock on a table
 * every other events test reads.
 *
 * <p>
 * The non-ACTION topic seeded above every ACTION one is what makes the sequence assertion mean anything: it is the row
 * a freshly issued {@code action_item} id would collide with, and V106's {@code setval} is the last statement to touch
 * that sequence.
 */
class ActionItemBackfillTest {

    private static final String ORG = "default";
    private static final String BOB = "bob";
    private static final String ALICE = "alice";

    private static DedicatedPostgresContainer pg;

    private static long communityId;
    private static long legacySessionId;
    private static long legacyActionTopicId;
    private static long legacyDoneTopicId;
    private static long survivingTopicId;

    @BeforeAll
    static void migrateAroundTheLegacyRows() {

        pg = new DedicatedPostgresContainer();
        pg.start();
        flyway("104").migrate();
        seedLegacyActionTopics();
        flyway(null).migrate();
    }

    @AfterAll
    static void stop() {

        pg.stop();
    }

    @Test
    void anExistingActionTopicBecomesAnActionItemUnderTheSameId() {

        var row = one("SELECT * FROM action_item WHERE id = " + legacyActionTopicId);

        assertThat(row.get("title")).isEqualTo("Review service X's carbon footprint");
        assertThat(row.get("raised_by_user_id")).isEqualTo(ALICE);
        assertThat(row.get("assignee_user_id")).isEqualTo(BOB);
        assertThat(row.get("due_date")).hasToString("2026-09-30");
        assertThat(row.get("origin_session_id")).isEqualTo(legacySessionId);
        assertThat(row.get("checkpoint_session_id")).isNull();
        assertThat(row.get("outcome")).isEqualTo("OPEN");
    }

    @Test
    void aDoneActionTopicArrivesDone() {

        assertThat(one("SELECT outcome FROM action_item WHERE id = " + legacyDoneTopicId).get("outcome"))
                .isEqualTo("DONE");
    }

    @Test
    void itsTagsCameWithIt() {

        assertThat(strings("SELECT tag FROM action_item_tag WHERE action_item_id = " + legacyActionTopicId))
                .containsExactlyInAnyOrder("green-it", "audit");
    }

    @Test
    void noActionTopicIsLeftBehind() {

        assertThat(strings("SELECT id FROM topic")).containsExactly(String.valueOf(survivingTopicId));
    }

    /**
     * The expertise graph keys {@code SourceType.ACTION_ITEM} signals on this id, so an id reissued over a surviving
     * topic's id would silently overwrite that topic's credit. V106's own {@code setval} has to hold this: it is the
     * last statement to touch the sequence, and a bare {@code max(action_item.id) + 1} there drops it back below the
     * surviving non-ACTION topic.
     */
    @Test
    void aNewActionItemDoesNotCollideWithASurvivingTopicId() {

        var fresh = insertReturningId(
                "INSERT INTO action_item (organization_id, community_id, title, description, raised_by_user_id, "
                        + "outcome, created_at, updated_at, version) VALUES ('" + ORG + "', " + communityId
                        + ", 'Fresh', '', '" + ALICE + "', 'OPEN', now(), now(), 0) RETURNING id");

        assertThat(fresh).isGreaterThan(survivingTopicId);
    }

    private static Flyway flyway(String target) {

        return target == null ? CloudMigrationChain.CLOUD.on(pg) : CloudMigrationChain.CLOUD.upTo(pg, target);
    }

    private static void seedLegacyActionTopics() {

        execute("INSERT INTO community_kind (organization_id, label, created_at, updated_at, version) VALUES ('" + ORG
                + "', 'Guild', now(), now(), 0)");
        communityId = insertReturningId(
                "INSERT INTO communities (organization_id, slug, name, kind_id, description, status, created_at, "
                        + "updated_at, version) SELECT '" + ORG + "', 'backfill-guild', 'Backfill Guild', k.id, '', "
                        + "'ACTIVE', now(), now(), 0 FROM community_kind k WHERE k.organization_id = '" + ORG
                        + "' AND k.label = 'Guild' RETURNING id");
        legacySessionId = insertReturningId(
                "INSERT INTO community_session (organization_id, community_id, status, scheduled_at, notes, "
                        + "recording_url, has_time, created_at, updated_at, version) VALUES ('" + ORG + "', "
                        + communityId + ", 'HELD', TIMESTAMPTZ '2026-09-01T18:00:00Z', '', '', true, now(), now(), 0) "
                        + "RETURNING id");

        legacyActionTopicId = insertReturningId(legacyTopic("ACTION", "'Review service X''s carbon footprint', '', '"
                + ALICE + "', 'PROPOSED', '" + BOB + "', DATE '2026-09-30', " + legacySessionId));
        execute("INSERT INTO topic_tag (topic_id, tag) VALUES (" + legacyActionTopicId + ", 'green-it'), ("
                + legacyActionTopicId + ", 'audit')");
        legacyDoneTopicId = insertReturningId(
                legacyTopic("ACTION", "'Already handled', '', '" + ALICE + "', 'DONE', NULL, NULL, NULL"));
        survivingTopicId = insertReturningId(
                legacyTopic("REQUEST", "'Survives the backfill', '', '" + ALICE + "', 'PROPOSED', NULL, NULL, NULL"));
    }

    // values: title, description, proposer, status, assignee, due date, origin session.
    private static String legacyTopic(String kind, String values) {

        return "INSERT INTO topic (organization_id, community_id, kind, title, description, proposer_user_id, status, "
                + "assignee_user_id, due_date, origin_session_id, created_at, updated_at, version) SELECT '" + ORG
                + "', " + communityId + ", '" + kind + "', " + values + ", now(), now(), 0 RETURNING id";
    }

    private static long insertReturningId(String sql) {

        try (var connection = connect();
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException(sql, e);
        }
    }

    private static void execute(String sql) {

        try (var connection = connect(); var statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException(sql, e);
        }
    }

    private static Map<String, Object> one(String sql) {

        try (var connection = connect();
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            rows.next();
            var meta = rows.getMetaData();
            var row = new LinkedHashMap<String, Object>();
            for (var column = 1; column <= meta.getColumnCount(); column++) {
                row.put(meta.getColumnLabel(column), rows.getObject(column));
            }
            return row;
        } catch (SQLException e) {
            throw new IllegalStateException(sql, e);
        }
    }

    private static List<String> strings(String sql) {

        try (var connection = connect();
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            var values = new ArrayList<String>();
            while (rows.next()) {
                values.add(rows.getString(1));
            }
            return values;
        } catch (SQLException e) {
            throw new IllegalStateException(sql, e);
        }
    }

    private static Connection connect() throws SQLException {

        return DriverManager.getConnection(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
    }
}
