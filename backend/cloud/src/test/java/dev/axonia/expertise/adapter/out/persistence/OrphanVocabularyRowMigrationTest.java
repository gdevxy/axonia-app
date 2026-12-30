package dev.axonia.expertise.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ContextConfiguration;

import dev.axonia.AxoniaApplication;
import dev.axonia.expertise.domain.SignalRow;
import dev.axonia.expertise.domain.SignalSource;
import dev.axonia.expertise.domain.SignalType;
import dev.axonia.expertise.domain.SourceType;
import dev.axonia.expertise.domain.TagPair;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

/**
 * Verifies V7 against the vocabulary rows V5 manufactured: an alias whose variant, or a dismissal whose pair, names a
 * tag the community never signalled.
 *
 * <p>
 * Flyway has already run V7 at container start, against tables the tests had not yet filled, so each test seeds its own
 * fixture and then replays the real migration script off the classpath. Deleting rows that should not be there is
 * idempotent, so a second run of it says exactly what a first run on legacy data would have said.
 *
 * <p>
 * Runs as the Testcontainers superuser (table owner), which bypasses RLS: no {@code app.current_org} session variable
 * is needed. This matches the pattern used across all {@code JdbcTestSupport} integration tests in this codebase.
 */
@ContextConfiguration(classes = AxoniaApplication.class, inheritLocations = false)
class OrphanVocabularyRowMigrationTest extends ExpertiseJdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V7__prune_orphan_vocabulary_rows.sql";

    private static final String ORG = "default";
    private static final long COMMUNITY = 1L;
    private static final long OTHER_COMMUNITY = 2L;
    private static final Instant OCCURRED = Instant.parse("2026-01-15T10:00:00Z");

    @Autowired
    private SignalWriter signalWriter;

    @Autowired
    private TagAliasRepositoryImpl aliases;

    @Autowired
    private TagDismissalRepositoryImpl dismissals;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void anAliasSurvivesOnlyInTheCommunityThatSignalledItsVariant() throws IOException {

        signal(COMMUNITY, 10L, "kafak");
        signal(OTHER_COMMUNITY, 11L, "kafka");
        aliases.addAlias(ORG, COMMUNITY, "kafak", "kafka");
        aliases.addAlias(ORG, OTHER_COMMUNITY, "kafak", "kafka");

        runMigration();

        assertThat(aliases.aliasMap(ORG, COMMUNITY)).containsExactly(entry("kafak", "kafka"));
        assertThat(aliases.aliasMap(ORG, OTHER_COMMUNITY)).isEmpty();
    }

    @Test
    void aDismissalSurvivesWhenTheCommunitySignalledBothOfItsTags() throws IOException {

        signal(COMMUNITY, 20L, "kafka");
        signal(COMMUNITY, 21L, "kafla");
        dismissals.addDismissal(ORG, COMMUNITY, "kafka", "kafla");

        runMigration();

        assertThat(dismissals.dismissedPairs(ORG, COMMUNITY)).containsExactly(new TagPair("kafka", "kafla"));
    }

    @Test
    void aDismissalNamingATagTheCommunityNeverSignalledIsPruned() throws IOException {

        signal(COMMUNITY, 30L, "kafka");
        dismissals.addDismissal(ORG, COMMUNITY, "kafka", "kafla");

        runMigration();

        assertThat(dismissals.dismissedPairs(ORG, COMMUNITY)).isEmpty();
    }

    @Test
    void aDismissalNamingACanonicalThatOutlivedItsOwnSignalsSurvives() throws IOException {

        signal(COMMUNITY, 40L, "kafak");
        signal(COMMUNITY, 41L, "kubernetes");
        aliases.addAlias(ORG, COMMUNITY, "kafak", "kafka");
        dismissals.addDismissal(ORG, COMMUNITY, "kafka", "kubernetes");

        runMigration();

        assertThat(dismissals.dismissedPairs(ORG, COMMUNITY)).containsExactly(new TagPair("kafka", "kubernetes"));
    }

    private void signal(long communityId, long sourceId, String tag) {

        signalWriter.replaceSource(new SignalSource(ORG, communityId, SourceType.TOPIC, sourceId),
                List.of(new SignalRow("alice", tag, SignalType.OFFERED, OCCURRED)));
    }

    private void runMigration() throws IOException {

        jdbc.getJdbcTemplate().execute(new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8));
    }
}
