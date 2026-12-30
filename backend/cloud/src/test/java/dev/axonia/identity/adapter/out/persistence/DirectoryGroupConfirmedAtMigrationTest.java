package dev.axonia.identity.adapter.out.persistence;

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
 * Verifies V83 against the groups that exist when it runs. Flyway has already applied it at container start, so each
 * test seeds its own pre-migration rows (with a null {@code confirmed_at}) and replays the real script off the
 * classpath.
 *
 * <p>
 * The whole risk of this migration is on the backfill. Every existing group was provisioned before the confirmation
 * rule existed, so leaving them null would take every group-conferred role away from every customer on deploy - the
 * exact silent denial the hold is careful not to cause.
 */
class DirectoryGroupConfirmedAtMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V83__directory_group_confirmed_at.sql";

    private static final Instant PROVISIONED_AT = Instant.parse("2026-02-11T07:45:00Z");
    private static final Instant PROVISIONED_LATER = Instant.parse("2026-05-03T13:20:00Z");
    private static final Instant VOUCHED_AT = Instant.parse("2026-08-20T16:05:00Z");

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void everyExistingGroupIsConfirmedAsOfWhenItWasProvisioned() throws IOException {

        // given - two groups provisioned at different times, both predating the rule
        seedGroup("confirmed-at-org", "one", PROVISIONED_AT);
        seedGroup("confirmed-at-org", "two", PROVISIONED_LATER);

        runMigration();

        // then - each keeps its own date, so the value stays a fact about the row rather than about the deploy
        assertThat(confirmedAt("confirmed-at-org", "one")).isEqualTo(PROVISIONED_AT);
        assertThat(confirmedAt("confirmed-at-org", "two")).isEqualTo(PROVISIONED_LATER);
    }

    @Test
    void aReplayLeavesARealConfirmationAlone() throws IOException {

        // given - a group an administrator has since vouched for, whose confirmed_at is the moment they did so and
        // not the moment the row was provisioned
        seedGroup("confirmed-at-replay-org", "vouched", PROVISIONED_AT);
        runMigration();
        jdbc.update("UPDATE directory_group SET confirmed_at = :at WHERE organization_id = :org",
                Map.of("at", Timestamp.from(VOUCHED_AT), "org", "confirmed-at-replay-org"));

        runMigration();

        // then - without the WHERE clause the replay would rewrite it back to created_at, losing the fact
        assertThat(confirmedAt("confirmed-at-replay-org", "vouched")).isEqualTo(VOUCHED_AT);
    }

    @Test
    void theColumnIsNullableSoAGroupCanBeHeld() {

        // when
        var nullable = jdbc.queryForObject("SELECT is_nullable FROM information_schema.columns "
                + "WHERE table_schema = 'public' AND table_name = 'directory_group' "
                + "AND column_name = 'confirmed_at'", Map.of(), String.class);

        // then - null is the held state, so a NOT NULL here would leave the guard nowhere to record itself
        assertThat(nullable).isEqualTo("YES");
    }

    private void seedGroup(String organizationId, String suffix, Instant provisionedAt) {

        jdbc.update(
                "INSERT INTO directory_group (organization_id, scim_id, display_name, reconciliation_key, "
                        + "created_at, updated_at, version, confirmed_at) "
                        + "VALUES (:org, :key, :key, :key, :at, :at, 0, NULL)",
                Map.of("org", organizationId, "key", organizationId + "-" + suffix, "at",
                        Timestamp.from(provisionedAt)));
    }

    private Instant confirmedAt(String organizationId, String suffix) {

        return jdbc.queryForObject(
                "SELECT confirmed_at FROM directory_group WHERE organization_id = :org AND reconciliation_key = :key",
                Map.of("org", organizationId, "key", organizationId + "-" + suffix), Timestamp.class).toInstant();
    }

    private void runMigration() throws IOException {

        jdbc.getJdbcTemplate().execute(new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8));
    }
}
