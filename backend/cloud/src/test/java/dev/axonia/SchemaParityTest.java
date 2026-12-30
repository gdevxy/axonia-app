package dev.axonia;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.shared.api.personaldata.PersonalDataFootprint;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The open schema is the same schema in both editions. One database is migrated by the Cloud's chain and one by the
 * Self-hosted chain; with everything the Cloud owns set aside, every table, column, constraint, index, policy, trigger,
 * grant, sequence, comment, view, function, type, role, role membership and row the catalogue holds must match. What
 * "the Cloud owns" means is never read off the difference: it is the closed modules' footprints plus
 * {@link CloudOnlySchema}, so a Cloud migration that touches an open table, and an open migration the other chain
 * lacks, both fail here.
 */
class SchemaParityTest extends CloudFootprintTestSupport {

    /** The facets both schemas hold facts for today, so a query that sees nothing fails here. */
    private static final Set<String> HELD_TODAY = Set.of(SchemaCatalog.TABLES, "columns", "constraints", "indexes",
            SchemaCatalog.POLICIES, "table grants", "column grants", "sequences", "sequence grants",
            SchemaCatalog.ROLES, "schema grants", "default privileges", "extensions", SchemaCatalog.ROWS);

    /**
     * The facets empty in at least one schema today. Each was shown to see its objects by a calibration probe, a
     * scratch Cloud migration that creates one and fails {@link #everyOpenObjectIsIdenticalInBothEditions}.
     */
    private static final Set<String> PROBED_BY_CALIBRATION = Set.of(SchemaCatalog.ROLE_MEMBERSHIPS, "role settings",
            SchemaCatalog.TRIGGERS, "sequences no column owns", "comments", SchemaCatalog.VIEWS,
            SchemaCatalog.FUNCTIONS, SchemaCatalog.TYPES);

    /** Facets about the database rather than one schema, compared with the open schema already. */
    private static final Set<String> DATABASE_WIDE = Set.of(SchemaCatalog.ROLES, SchemaCatalog.ROLE_MEMBERSHIPS,
            "role settings", "default privileges", "extensions");

    private static final Map<String, String> HINTS = Map.of(SchemaCatalog.ROWS,
            "; a migration that seeds rows writes literal values only, never now() or a generated id, so both chains "
                    + "leave the same rows");

    private static final DedicatedPostgresContainer CLOUD = new DedicatedPostgresContainer();

    private static final DedicatedPostgresContainer SELF_HOSTED = new DedicatedPostgresContainer();

    private static Map<String, Set<SchemaFact>> cloud;

    private static Map<String, Set<SchemaFact>> selfHosted;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private List<PersonalDataFootprint> footprints;

    @BeforeAll
    static void migrateBothEditions() throws SQLException {

        CLOUD.start();
        SELF_HOSTED.start();
        CloudMigrationChain.CLOUD.on(CLOUD).migrate();
        MigrationChain.SELF_HOSTED.on(SELF_HOSTED).migrate();
        cloud = SchemaCatalog.of(CLOUD);
        selfHosted = SchemaCatalog.of(SELF_HOSTED);
    }

    @AfterAll
    static void stop() {

        CLOUD.stop();
        SELF_HOSTED.stop();
    }

    @Test
    void everyOpenObjectIsIdenticalInBothEditions() {

        // given
        var cloudOnlyTables = cloudOnlyTables();

        // then
        SoftAssertions.assertSoftly(softly -> cloud.forEach((facet, facts) -> softly
                .assertThat(facts.stream().filter(fact -> !isCloudOnly(facet, fact, cloudOnlyTables)).toList())
                .as("%s of the open schema, Cloud chain against Self-hosted chain: an open object changes in core's "
                        + "db/migration, which both editions run; an object only the Cloud runs goes in db/cloud and is "
                        + "registered in CloudOnlySchema%s", facet, HINTS.getOrDefault(facet, ""))
                .containsExactlyInAnyOrderElementsOf(selfHosted.get(facet))));
    }

    /**
     * Quartz's schema is open and the Cloud adds nothing to it, so it matches fact for fact, with no Cloud-only set
     * aside and no footprint to claim its tables: they hold no personal data (ADR-0009).
     */
    @Test
    void theSchedulerSchemaIsIdenticalInBothEditions() throws SQLException {

        // when
        var cloudScheduler = SchemaCatalog.of(CLOUD, "scheduler");
        var selfHostedScheduler = SchemaCatalog.of(SELF_HOSTED, "scheduler");

        // then
        assertThat(selfHostedScheduler.get(SchemaCatalog.TABLES)).as("the scheduler schema's tables").hasSize(11);
        SoftAssertions.assertSoftly(softly -> cloudScheduler.forEach((facet, facts) -> {
            if (!DATABASE_WIDE.contains(facet)) {
                softly.assertThat(facts).as("%s of the scheduler schema, Cloud chain against Self-hosted chain", facet)
                        .containsExactlyInAnyOrderElementsOf(selfHostedScheduler.get(facet));
            }
        }));
    }

    @Test
    void everyTableTheCloudAddsIsClaimedByAClosedModule() {

        // when
        var added = new TreeSet<>(names(cloud, SchemaCatalog.TABLES));
        added.removeAll(names(selfHosted, SchemaCatalog.TABLES));

        // then
        assertThat(added)
                .as("tables only the Cloud's chain creates, against the closed modules' footprints: a table "
                        + "the open core needs belongs in db/migration, any other in a closed module's footprint")
                .isEqualTo(cloudOnlyTables());
        assertThat(names(selfHosted, SchemaCatalog.TABLES)).as("the Self-hosted schema is the open modules' tables")
                .isEqualTo(claimed(false));
    }

    @Test
    void everyRegisteredCloudOnlyObjectExistsInTheCloudAlone() {

        // then
        CloudOnlySchema.BY_FACET.forEach((facet, registered) -> {
            var selfHostedKeys = keys(selfHosted, facet);
            assertThat(registered)
                    .as("%s registered in CloudOnlySchema that the Cloud's schema does not hold: drop the entry", facet)
                    .isSubsetOf(keys(cloud, facet));
            assertThat(registered)
                    .as("%s registered in CloudOnlySchema that the Self-hosted schema holds too: it is open, so drop "
                            + "the entry", facet)
                    .noneMatch(selfHostedKeys::contains);
        });
        assertThat(Stream.concat(CloudOnlySchema.POLICIES_ON_OPEN_TABLES.stream(),
                CloudOnlySchema.TRIGGERS_ON_OPEN_TABLES.stream()))
                .allSatisfy(entry -> assertThat(claimed(false)).contains(entry.substring(0, entry.indexOf('.'))));
    }

    @Test
    void theCatalogueSeesEveryKindOfObjectBothSchemasHoldToday() {

        // given
        var classified = Stream.concat(HELD_TODAY.stream(), PROBED_BY_CALIBRATION.stream()).toList();

        // then
        assertThat(cloud.keySet()).as("every facet is either held by both schemas today or probed by calibration")
                .containsExactlyInAnyOrderElementsOf(classified);
        assertThat(HELD_TODAY).allSatisfy(facet -> {
            assertThat(cloud.get(facet)).as(facet).isNotEmpty();
            assertThat(selfHosted.get(facet)).as(facet).isNotEmpty();
        });
        assertThat(selfHosted.get("column grants")).extracting(SchemaFact::role).contains("axonia_communication_read");
    }

    private static boolean isCloudOnly(String facet, SchemaFact fact, Set<String> cloudOnlyTables) {

        return cloudOnlyTables.contains(fact.owner()) || CloudOnlySchema.VIEWS.contains(fact.owner())
                || CloudOnlySchema.BY_FACET.getOrDefault(facet, Set.of()).contains(CloudOnlySchema.keyOf(facet, fact));
    }

    private Set<String> cloudOnlyTables() {

        return claimed(true);
    }

    private Set<String> claimed(boolean byAClosedModule) {

        var side = footprints.stream().filter(footprint -> ClosedModules.owns(footprint) == byAClosedModule).toList();
        return new TreeSet<>(new FootprintLayers(jdbc, side, List.of()).claimedTables());
    }

    private static Set<String> names(Map<String, Set<SchemaFact>> catalog, String facet) {

        return catalog.get(facet).stream().map(SchemaFact::owner).collect(Collectors.toCollection(TreeSet::new));
    }

    private static Set<String> keys(Map<String, Set<SchemaFact>> catalog, String facet) {

        return catalog.get(facet).stream().map(fact -> CloudOnlySchema.keyOf(facet, fact))
                .collect(Collectors.toCollection(TreeSet::new));
    }
}
