package dev.axonia.ring.adapter.out.persistence;

import java.sql.DriverManager;
import java.sql.SQLException;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import dev.axonia.CloudMigrationChain;
import dev.axonia.DedicatedPostgresContainer;

import static org.assertj.core.api.Assertions.assertThat;

/** V155 over a database that already holds rings on standings, on this class's own Postgres. */
class PersonRingMigrationTest {

    private static final DedicatedPostgresContainer PG = new DedicatedPostgresContainer();

    @BeforeAll
    static void migrateAroundTheOldRings() throws SQLException {

        PG.start();
        CloudMigrationChain.CLOUD.upTo(PG, "154").migrate();
        execute("INSERT INTO standing (subject, ring, paid_through, renewing, currency, started_at, created_at, "
                + "updated_at) VALUES "
                + "('lapsed', 'EMBER', DATE '2020-01-31', false, 'EUR', now(), '2020-01-01Z', '2020-01-02Z'), "
                + "('live', 'GOLD', DATE '2099-01-31', true, 'EUR', now(), now(), now())");
        CloudMigrationChain.CLOUD.on(PG).migrate();
    }

    @AfterAll
    static void stop() {

        PG.stop();
    }

    @Test
    void aRingOfALapsedStandingIsKept() throws SQLException {

        assertThat(single("SELECT ring FROM person_ring WHERE subject = 'lapsed' "
                + "AND created_at = '2020-01-01Z' AND updated_at = '2020-01-02Z'")).isEqualTo("EMBER");
    }

    @Test
    void aRingOfALiveStandingIsKeptAndTheStandingStays() throws SQLException {

        assertThat(single("SELECT ring FROM person_ring WHERE subject = 'live'")).isEqualTo("GOLD");
        assertThat(single("SELECT count(*) FROM standing")).isEqualTo("2");
    }

    private static void execute(String sql) throws SQLException {

        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static String single(String sql) throws SQLException {

        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            assertThat(rows.next()).isTrue();
            return rows.getString(1);
        }
    }
}
