package dev.axonia;

import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * One version sequence runs across the Cloud's three folders and the Self-hosted edition's own. The history is what
 * production applied up to the cut-over; everything newer is numbered above it, in the folder both editions run or in
 * an edition's own. That the history itself never changes is {@code MigrationCutOverTest}'s.
 */
class MigrationLayoutTest {

    private static final int CUT_OVER = 119;

    private static final int MIGRATIONS_IN_THE_HISTORY = 118;

    private static final String APPLIED_HISTORY_SHA_256 = "7a9ba2140eb196ce564032d4c8eaa2a11f7e5fe44fb3a5679cb8eac1a3e8e36a";

    private static final String SELF_HOSTED_ONLY = "backend/selfhosted-app/src/main/resources/db/selfhosted";

    private static final Pattern VERSIONED = Pattern.compile("V(\\d+)__.+\\.sql");

    @Test
    void theHistoryEndsAtTheCutOverAndTheBaselineStartsThere() {

        // when
        var history = MigrationFiles.versionsIn("db/cloud_history");

        // then
        assertThat(history).hasSize(MIGRATIONS_IN_THE_HISTORY).doesNotHaveDuplicates().endsWith(CUT_OVER);
        assertThat(MigrationFiles.versionsIn("db/selfhosted-baseline")).containsExactly(CUT_OVER);
    }

    /**
     * The fixture {@code MigrationCutOverTest} holds the history to is the record of what production applied, and the
     * user compared it with production's own history before the deploy. Editing a history file and regenerating the
     * fixture with it would pass every other test and refuse the next production start.
     */
    @Test
    void theRecordOfWhatProductionAppliedNeverChanges() throws IOException, NoSuchAlgorithmException {

        // when
        var digest = MessageDigest.getInstance("SHA-256")
                .digest(new ClassPathResource("cloud-history-applied.tsv").getContentAsByteArray());

        // then
        assertThat(HexFormat.of().formatHex(digest)).as("cloud-history-applied.tsv is production's record and never "
                + "changes: revert the history file instead. A fixture regenerated on purpose must first be compared "
                + "with production's flyway_schema_history again").isEqualTo(APPLIED_HISTORY_SHA_256);
    }

    @Test
    void everyMigrationAfterTheCutOverIsNumberedAboveItAndOnce() throws IOException {

        // when
        var later = Stream
                .of(MigrationFiles.versionsIn("db/migration"), MigrationFiles.versionsIn("db/cloud"), selfHostedOnly())
                .flatMap(List::stream).toList();

        // then
        assertThat(later).as("versions used twice across db/migration, db/cloud and db/selfhosted")
                .doesNotHaveDuplicates();
        assertThat(later).allSatisfy(version -> assertThat(version).isGreaterThan(CUT_OVER));
    }

    /** The Self-hosted edition's own folder is not on the Cloud's classpath, so it is read from the repository. */
    private static List<Integer> selfHostedOnly() throws IOException {

        try (var files = Files.list(RepositoryRoot.file(SELF_HOSTED_ONLY))) {
            return files.map(file -> VERSIONED.matcher(file.getFileName().toString())).filter(Matcher::matches)
                    .map(name -> Integer.valueOf(name.group(1))).toList();
        }
    }
}
