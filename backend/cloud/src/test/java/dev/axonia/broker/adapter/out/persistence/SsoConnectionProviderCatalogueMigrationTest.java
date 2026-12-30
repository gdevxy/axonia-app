package dev.axonia.broker.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies V90 against the connections that exist when it runs. Flyway applied it at container start against an empty
 * table, so every test here seeds its own pre-migration row and replays the migration's own statements, read off the
 * classpath, so the test and the migration can never drift apart.
 */
class SsoConnectionProviderCatalogueMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V90__sso_connection_provider_catalogue.sql";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void splitsTheOldSentinelByTheProtocolItAlwaysMeant() throws IOException {

        // given the two shapes a KEYCLOAK row could take before the catalogue existed
        insertConnection("split-oidc", "OIDC", "KEYCLOAK");
        insertConnection("split-saml", "SAML", "KEYCLOAK");

        replayMigration();

        // then each names the generic entry for the protocol it already spoke
        assertThat(providerOf("split-oidc")).isEqualTo("GENERIC_OIDC");
        assertThat(providerOf("split-saml")).isEqualTo("GENERIC_SAML");
    }

    @Test
    void leavesEveryRowThatAlreadyNamedItsVendorAlone() throws IOException {

        // given a row the sentinel never applied to
        insertConnection("entra-row", "OIDC", "ENTRA");

        replayMigration();

        // then the migration touched nothing it was not written for
        assertThat(providerOf("entra-row")).isEqualTo("ENTRA");
    }

    private String providerOf(String organizationId) {

        return jdbc.queryForObject("SELECT provider FROM sso_connection WHERE organization_id = :org",
                Map.of("org", organizationId), String.class);
    }

    private void insertConnection(String organizationId, String protocol, String provider) {

        jdbc.update("INSERT INTO sso_connection (organization_id, protocol, display_name, status, email_domains, "
                + "keycloak_idp_alias, provider, health, created_at, updated_at, version) "
                + "VALUES (:org, :protocol, 'Acme', 'ENABLED', '', :org, :provider, 'HEALTHY', " + ":now, :now, 0)",
                Map.of("org", organizationId, "protocol", protocol, "provider", provider, "now",
                        Timestamp.from(Instant.now())));
    }

    /**
     * Replays V90's own statements against rows the test seeded. The whole file is statements, so it is read and split
     * rather than excerpted by name: one added later is replayed too, instead of being silently skipped by a test that
     * only knew about the two written today.
     */
    private void replayMigration() throws IOException {

        var script = new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8);
        var executable = script.lines().filter(line -> !line.strip().startsWith("--"))
                .collect(Collectors.joining("\n"));
        var statements = Arrays.stream(executable.split(";")).map(String::strip).filter(s -> !s.isEmpty()).toList();

        assertThat(statements).describedAs("V90 must carry the statements this test replays").isNotEmpty();
        statements.forEach(statement -> jdbc.getJdbcTemplate().execute(statement));
    }
}
