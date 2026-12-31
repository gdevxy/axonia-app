package dev.axonia.departure.adapter.out.persistence;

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

/** V160 over a database whose directories have switched people off already, on this class's own Postgres. */
class DirectoryDepartureMigrationTest {

    private static final DedicatedPostgresContainer PG = new DedicatedPostgresContainer();

    @BeforeAll
    static void migrateAroundPeopleSwitchedOff() throws SQLException {

        PG.start();
        CloudMigrationChain.CLOUD.upTo(PG, "159").migrate();
        execute("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES "
                + "('northwind', 'Northwind', 'ENTERPRISE', now(), now())");
        person("pushed", "'pushed'", "'ext-pushed'", false);
        person("grouped", "'grouped'", "NULL", false);
        person("removed", "'removed'", "'ext-removed'", false);
        person("left", "'left'", "NULL", false);
        person("present", "'present'", "'ext-present'", true);
        person("never-signed-in", "NULL", "'ext-never'", false);
        execute("INSERT INTO directory_group (organization_id, scim_id, display_name, reconciliation_key, created_at, "
                + "updated_at, version) VALUES ('northwind', 'group-1', 'Engineering', 'group-1', now(), now(), 0)");
        execute("INSERT INTO directory_group_member (organization_id, group_id, user_scim_id, created_at, updated_at, version) "
                + "SELECT 'northwind', id, 'scim-grouped', now(), now(), 0 FROM directory_group");
        execute("INSERT INTO organization_departure (organization_id, subject, reason, departed_at) VALUES "
                + "('northwind', 'removed', 'REMOVED', '2026-02-02Z')");
        CloudMigrationChain.CLOUD.on(PG).migrate();
    }

    @AfterAll
    static void stop() {

        PG.stop();
    }

    @Test
    void whoeverADirectorySwitchedOffIsRecordedSinceThen() throws SQLException {

        assertThat(rows("SELECT subject FROM organization_departure WHERE reason = 'DIRECTORY' "
                + "AND departed_at = '2026-01-01Z' AND identity_pending ORDER BY subject"))
                .containsExactly("grouped", "pushed");
    }

    @Test
    void aDepartureRecordedBeforeKeepsItsReason() throws SQLException {

        assertThat(rows("SELECT reason || ' ' || (departed_at = '2026-02-02Z') FROM organization_departure "
                + "WHERE subject = 'removed'")).containsExactly("REMOVED true");
        assertThat(rows("SELECT count(*) FROM organization_departure")).containsExactly("3");
    }

    private static void person(String name, String subject, String externalId, boolean active) throws SQLException {

        execute("INSERT INTO identity_user (organization_id, user_id, external_id, display_name, scim_id, arrival, "
                + "active, created_at, updated_at, version) VALUES ('northwind', %s, %s, '%s', 'scim-%s', "
                        .formatted(subject, externalId, name, name)
                + "'SYNCED', %s, '2026-01-01Z', '2026-01-01Z', 0)".formatted(active));
    }

    private static void execute(String sql) throws SQLException {

        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static List<String> rows(String sql) throws SQLException {

        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
                var statement = connection.createStatement();
                var result = statement.executeQuery(sql)) {
            var rows = new ArrayList<String>();
            while (result.next()) {
                rows.add(result.getString(1));
            }
            return rows;
        }
    }
}
