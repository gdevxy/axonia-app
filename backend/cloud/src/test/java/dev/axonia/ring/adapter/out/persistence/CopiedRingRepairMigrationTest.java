package dev.axonia.ring.adapter.out.persistence;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.axonia.CloudMigrationChain;
import dev.axonia.DedicatedPostgresContainer;

import static org.assertj.core.api.Assertions.assertThat;

/** V157 over what the minutes around V155 left behind, on this class's own Postgres. */
class CopiedRingRepairMigrationTest {

    private static final DedicatedPostgresContainer PG = new DedicatedPostgresContainer();

    @BeforeAll
    static void migrateAroundTheWindow() throws SQLException {

        PG.start();
        CloudMigrationChain.CLOUD.upTo(PG, "154").migrate();
        execute("INSERT INTO standing (subject, ring, paid_through, renewing, currency, started_at, created_at, "
                + "updated_at) SELECT subject, 'EMBER', DATE '2099-01-31', true, 'EUR', now(), "
                + "now() - interval '1 day', now() - interval '1 day' FROM unnest(ARRAY['erased', 'changed', "
                + "'chose-again', 'taken-off', 'untouched']) AS subject");
        CloudMigrationChain.CLOUD.upTo(PG, "156").migrate();

        execute("DELETE FROM standing WHERE subject = 'erased'");
        execute("UPDATE standing SET ring = 'GOLD', updated_at = now() WHERE subject = 'changed'");
        execute("UPDATE standing SET ring = 'GOLD', updated_at = now() WHERE subject = 'chose-again'");
        execute("UPDATE person_ring SET ring = 'TEAL', updated_at = now() + interval '1 minute' "
                + "WHERE subject = 'chose-again'");
        execute("DELETE FROM person_ring WHERE subject = 'taken-off'");
        execute("INSERT INTO person_ring (subject, ring, created_at, updated_at) VALUES ('new', 'FERN', "
                + "clock_timestamp(), clock_timestamp())");

        CloudMigrationChain.CLOUD.on(PG).migrate();
    }

    @AfterAll
    static void stop() {

        PG.stop();
    }

    @Test
    void aRingOfAnErasedPersonIsRemoved() throws SQLException {

        assertThat(ringsOf("erased")).isEmpty();
    }

    @Test
    void aRingChangedInTheWindowIsTakenOver() throws SQLException {

        assertThat(ringsOf("changed")).containsExactly("GOLD");
        assertThat(ringsOf("untouched")).containsExactly("EMBER");
    }

    @Test
    void aRingChosenAfterwardsWithoutAStandingStays() throws SQLException {

        assertThat(ringsOf("new")).containsExactly("FERN");
    }

    @Test
    void aNewerChoiceIsNotOverwritten() throws SQLException {

        assertThat(ringsOf("chose-again")).containsExactly("TEAL");
    }

    @Test
    void aRingTakenOffStaysOff() throws SQLException {

        assertThat(ringsOf("taken-off")).isEmpty();
    }

    private static void execute(String sql) throws SQLException {

        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static List<String> ringsOf(String subject) throws SQLException {

        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                var statement = connection.prepareStatement("SELECT ring FROM person_ring WHERE subject = ?")) {
            statement.setString(1, subject);
            try (var rows = statement.executeQuery()) {
                var rings = new ArrayList<String>();
                while (rows.next()) {
                    rings.add(rows.getString(1));
                }
                return rings;
            }
        }
    }
}
