package dev.axonia;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The production database crosses the cut-over untouched. Flyway validates an applied migration by version, type,
 * description and checksum, so the history is held to the record of those four, taken from the chain as it ran before
 * the files moved ({@code cloud-history-applied.tsv}, which the production history is compared with before the deploy).
 * The folder and package a migration was loaded from are not validated, and the second test proves that.
 */
class MigrationCutOverTest {

    private static final String APPLIED = """
            SELECT installed_rank, version, description, type, script, checksum, success
              FROM flyway_schema_history ORDER BY installed_rank""";

    private static final DedicatedPostgresContainer PG = new DedicatedPostgresContainer();

    private static JdbcTemplate jdbc;

    private static List<String> resolvedHistory;

    @BeforeAll
    static void start() {

        PG.start();
        jdbc = new JdbcTemplate(new DriverManagerDataSource(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword()));
        resolvedHistory = Arrays.stream(CloudMigrationChain.HISTORY.on(PG).info().all())
                .map(MigrationCutOverTest::validatedFields).toList();
    }

    @AfterAll
    static void stop() {

        PG.stop();
    }

    @Test
    void theHistoryResolvesToWhatProductionApplied() throws IOException {

        // given
        var applied = new ClassPathResource("cloud-history-applied.tsv").getContentAsString(StandardCharsets.UTF_8)
                .lines().toList();

        // then
        assertThat(resolvedHistory).as("version, description, type and checksum of every file of db/cloud_history, "
                + "against what the chain applied before the move: an edited, renamed, added or removed history file "
                + "refuses the next production start").isEqualTo(applied);
    }

    /**
     * Proves two things only: the package recorded for a Java migration is not validated, and the three folders
     * together add no pending or duplicate version at or below the cut-over. The Cloud's chain migrates the way the
     * application's start does, which validates every applied migration first and refuses the start on a mismatch. It
     * cannot fail on a changed checksum, since it applies and validates the same files;
     * {@link #theHistoryResolvesToWhatProductionApplied} holds that.
     */
    @Test
    void aDatabaseMigratedBeforeTheCutOverValidatesAfterIt() {

        // given - the history as production holds it: from one folder, its two Java migrations recorded under
        // db.migration
        CloudMigrationChain.HISTORY.on(PG).migrate();
        var recordedUnderTheOldPackage = jdbc.update("UPDATE flyway_schema_history "
                + "SET script = replace(script, 'db.cloud_history.', 'db.migration.') WHERE type = 'JDBC'");
        var before = jdbc.queryForList(APPLIED);
        var cutOver = MigrationFiles.versionsIn("db/cloud_history").getLast();
        var after = CloudMigrationChain.CLOUD.on(PG);

        // when
        var pending = Arrays.stream(after.info().pending()).map(migration -> migration.getVersion().getVersion())
                .map(Integer::valueOf).toList();
        after.migrate();

        // then
        assertThat(recordedUnderTheOldPackage).isEqualTo(2);
        assertThat(pending).as("only a migration written after the cut-over may be pending")
                .allSatisfy(version -> assertThat(version).isGreaterThan(cutOver));
        assertThat(jdbc.queryForList(APPLIED).subList(0, before.size())).isEqualTo(before);
    }

    private static String validatedFields(MigrationInfo migration) {

        return String.join("\t", migration.getVersion().getVersion(), migration.getDescription(),
                migration.getType().name(), migration.getChecksum() == null ? "" : migration.getChecksum().toString());
    }
}
