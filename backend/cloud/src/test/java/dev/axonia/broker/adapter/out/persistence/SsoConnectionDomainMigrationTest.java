package dev.axonia.broker.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies V86 against the connections that exist when it runs. Flyway has already applied the backfill at container
 * start against an empty table, so every test here seeds its own pre-migration connection and replays the migration's
 * own backfill statement, read off the classpath, so the test and the migration can never drift apart.
 */
class SsoConnectionDomainMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V86__sso_connection_domain.sql";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void backfill_givesEveryConnectionARouteCarryingItsExistingAlias() throws IOException {

        // given a connection created before the routes table existed
        insertConnection("org1", "Acme", "org1-acme", "acme.example");

        runBackfillStatement();

        // then the connection has exactly one route, on the alias its users are already linked to
        var routes = jdbc.queryForList(
                "SELECT domain, keycloak_idp_alias FROM sso_connection_domain WHERE organization_id = 'org1'",
                Map.of());
        assertThat(routes).singleElement().satisfies(r -> assertThat(r).containsEntry("domain", "acme.example")
                .containsEntry("keycloak_idp_alias", "org1-acme"));
    }

    @Test
    void backfill_givesAContestedDomainToTheOldestConnectionOnly() throws IOException {

        // given two connections in one organization that both declare the same domain, seeded after the
        // migration already ran once - so the migration's own backfill statement is replayed against them
        insertConnection("org2", "First", "org2-first", "shared.example");
        insertConnection("org2", "Second", "org2-second", "shared.example");

        runBackfillStatement();

        // then only one route exists for it, so the UNIQUE(domain) constraint cannot fail the deploy
        var owners = jdbc.queryForList(
                "SELECT keycloak_idp_alias FROM sso_connection_domain WHERE domain = 'shared.example'", Map.of(),
                String.class);
        assertThat(owners).containsExactly("org2-first");
    }

    private void insertConnection(String organizationId, String displayName, String alias, String emailDomains) {

        jdbc.update(
                "INSERT INTO sso_connection (organization_id, protocol, display_name, status, email_domains, "
                        + "keycloak_idp_alias, provider, health, created_at, updated_at, version) "
                        + "VALUES (:org, 'OIDC', :name, 'ENABLED', :domains, :alias, 'GENERIC_OIDC', 'HEALTHY', "
                        + ":now, :now, 0)",
                Map.of("org", organizationId, "name", displayName, "domains", emailDomains, "alias", alias, "now",
                        Timestamp.from(Instant.now())));
    }

    /**
     * Reads the migration's own INSERT statement off the classpath and executes it against rows the test seeded, so
     * this test and V86 can never drift apart. The migration file also contains the CREATE TABLE, the constraints and
     * the grants that ran once already at context start; only the trailing INSERT is replayed here.
     */
    private void runBackfillStatement() throws IOException {

        var script = new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8);
        var insertStart = script.indexOf("INSERT INTO public.sso_connection_domain");
        assertThat(insertStart).describedAs("V86 must contain the backfill INSERT this test replays").isPositive();
        var insertEnd = script.indexOf(';', insertStart);
        assertThat(insertEnd).describedAs("the backfill INSERT must be a single terminated statement").isPositive();
        var backfillStatement = script.substring(insertStart, insertEnd + 1);

        jdbc.getJdbcTemplate().execute(backfillStatement);
    }
}
