package dev.axonia.retired.adapter.out.persistence;

import java.sql.DriverManager;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import dev.axonia.CloudMigrationChain;
import dev.axonia.DedicatedPostgresContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V159 takes the back office's two tables and its role, rows and grants included, and nothing else. */
class BackofficeRecordsRemovalMigrationTest {

    private static final String ROLE = "axonia_backoffice_read";

    private static final DedicatedPostgresContainer PG = new DedicatedPostgresContainer();

    private static NamedParameterJdbcTemplate jdbc;

    private static int otherPoliciesBefore;

    @BeforeAll
    static void migrateOverExistingRecords() {

        PG.start();
        CloudMigrationChain.CLOUD.upTo(PG, "158").migrate();
        jdbc = new NamedParameterJdbcTemplate(
                new DriverManagerDataSource(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword()));
        jdbc.update("INSERT INTO backoffice_audit_event (occurred_at, operator_subject, action, outcome) "
                + "VALUES (now(), 'op-1', 'organization:provision', 'success')", Map.of());
        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) "
                + "VALUES ('kept', 'Kept', 'HUB', now(), now())", Map.of());
        assertThat(policiesFor(ROLE)).isPositive();
        otherPoliciesBefore = policiesNotFor(ROLE, "impersonation_session");

        CloudMigrationChain.CLOUD.upTo(PG, "159").migrate();
    }

    @AfterAll
    static void stop() {

        PG.stop();
    }

    @Test
    void bothTablesAreGone() {

        assertThat(jdbc.queryForList(
                "SELECT tablename FROM pg_tables WHERE tablename IN ('backoffice_audit_event', 'impersonation_session')",
                Map.of(), String.class)).isEmpty();
    }

    @Test
    void theRoleIsGoneAndNobodyCanLogInAsIt() {

        assertThat(count("SELECT count(*) FROM pg_roles WHERE rolname = :role", Map.of("role", ROLE))).isZero();
        assertThatThrownBy(() -> DriverManager.getConnection(PG.getJdbcUrl(), ROLE, "backoffice_read").close())
                .hasMessageContaining("authentication failed");
    }

    @Test
    void everyOtherPolicyAndRowStays() {

        assertThat(policiesNotFor(ROLE, "impersonation_session")).isEqualTo(otherPoliciesBefore);
        assertThat(count("SELECT count(*) FROM pg_policies WHERE policyname = 'backoffice_read'", Map.of())).isZero();
        assertThat(count("SELECT count(*) FROM organization WHERE id = 'kept'", Map.of())).isOne();
    }

    private static int policiesFor(String role) {

        return count("SELECT count(*) FROM pg_policies WHERE :role = ANY (roles)", Map.of("role", role));
    }

    private static int policiesNotFor(String role, String droppedTable) {

        return count("SELECT count(*) FROM pg_policies WHERE NOT :role = ANY (roles) AND tablename <> :table",
                Map.of("role", role, "table", droppedTable));
    }

    private static int count(String sql, Map<String, String> params) {

        return jdbc.queryForObject(sql, params, Integer.class);
    }
}
