package dev.axonia.identity.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.JdbcTestSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies the {@code directory_group} half of V41: the uniqueness the SCIM create path now relies on, and the dedupe
 * that has to clear the way for it on the very accounts the fix exists for - the ones that already collected duplicate
 * groups while nothing refused them.
 *
 * <p>
 * Flyway has already run V41 at container start, so the pre-fix state can no longer be created. Like
 * {@code RoleBindingUniquenessMigrationTest}, this test puts the old schema back, seeds the duplicates it allowed, and
 * replays the real statements off the classpath rather than a hand-copy of them. {@code @DataJdbcTest} rolls the
 * transaction back, and Postgres DDL is transactional, so the schema it borrowed is restored with it.
 */
class DirectoryGroupUniquenessMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V41__record_arrival_and_backfill_scim_id.sql";
    private static final String CONSTRAINT = "uq_directory_group_organization_reckey";
    private static final String ORG = "directory-group-uniqueness";
    private static final String KEY = "platform-guild";
    private static final Timestamp WHEN = Timestamp.from(Instant.parse("2026-08-08T00:00:00Z"));

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void aSecondGroupOnAKeyTheAccountAlreadyHasIsRejectedBySchema() {

        seedOrganization();
        insertGroup("g-1", "Platform Guild", KEY);

        assertThatThrownBy(() -> insertGroup("g-2", "Platform Guild Again", KEY))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void twoAccountsMayEachHaveAGroupOnTheSameKey() {

        seedOrganization();
        seedOrganization("directory-group-uniqueness-rival");
        insertGroup("g-1", "Platform Guild", KEY);

        assertThat(insertGroup("directory-group-uniqueness-rival", "g-2", "Platform Guild", KEY)).isNotNull();
    }

    @Test
    void theDedupeKeepsTheOriginalGroupAndMovesTheDuplicatesMembersOntoIt() throws IOException {

        seedOrganization();
        restoreThePreMigrationSchema();
        var survivor = insertGroup("g-1", "Platform Guild", KEY);
        var loser = insertGroup("g-2", "Platform Guild", KEY);
        insertMember(survivor, "scim-shared");
        insertMember(loser, "scim-shared");
        insertMember(loser, "scim-only-on-the-duplicate");

        replayTheDirectoryGroupStatements();

        assertThat(groupIds()).containsExactly(survivor);
        assertThat(memberScimIdsOf(survivor)).containsExactlyInAnyOrder("scim-shared", "scim-only-on-the-duplicate");
    }

    /**
     * Three groups on one key, with a member sitting on both losers and absent from the survivor - somebody who joined
     * after the first duplicate stopped receiving pushes. {@code uq_directory_group_member} is enforced per row as the
     * UPDATE runs, so re-pointing both of that member's rows aborts the migration, and the application does not start,
     * on exactly the accounts this constraint exists for.
     */
    @Test
    void theDedupeMovesAMemberSittingOnTwoDuplicatesExactlyOnce() throws IOException {

        seedOrganization();
        restoreThePreMigrationSchema();
        var survivor = insertGroup("g-1", "Platform Guild", KEY);
        var firstLoser = insertGroup("g-2", "Platform Guild", KEY);
        var secondLoser = insertGroup("g-3", "Platform Guild", KEY);
        insertMember(survivor, "scim-on-the-survivor");
        insertMember(firstLoser, "scim-on-both-losers");
        insertMember(secondLoser, "scim-on-both-losers");
        insertMember(secondLoser, "scim-only-on-the-last-duplicate");

        replayTheDirectoryGroupStatements();

        assertThat(groupIds()).containsExactly(survivor);
        assertThat(memberScimIdsOf(survivor)).containsExactlyInAnyOrder("scim-on-the-survivor", "scim-on-both-losers",
                "scim-only-on-the-last-duplicate");
    }

    @Test
    void theDedupeLeavesAGroupNobodyDuplicatedAlone() throws IOException {

        seedOrganization();
        restoreThePreMigrationSchema();
        var only = insertGroup("g-1", "Platform Guild", KEY);
        insertMember(only, "scim-1");

        replayTheDirectoryGroupStatements();

        assertThat(groupIds()).containsExactly(only);
        assertThat(memberScimIdsOf(only)).containsExactly("scim-1");
    }

    @Test
    void theDedupeLeavesTheConstraintInPlaceAfterwards() throws IOException {

        seedOrganization();
        restoreThePreMigrationSchema();
        insertGroup("g-1", "Platform Guild", KEY);
        insertGroup("g-2", "Platform Guild", KEY);

        replayTheDirectoryGroupStatements();

        assertThatThrownBy(() -> insertGroup("g-3", "Platform Guild", KEY))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void restoreThePreMigrationSchema() {

        jdbc.getJdbcTemplate().execute("ALTER TABLE public.directory_group DROP CONSTRAINT " + CONSTRAINT);
        jdbc.getJdbcTemplate().execute("CREATE INDEX idx_directory_group_organization_reckey"
                + " ON public.directory_group USING btree (organization_id, reconciliation_key)");
    }

    /**
     * The statements of V41 that name {@code directory_group}, replayed in file order. V41 as a whole cannot be re-run
     * - its first statement adds a column that now exists - and copying the dedupe into this file would leave the test
     * passing while the migration says something else.
     */
    private void replayTheDirectoryGroupStatements() throws IOException {

        var script = new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8);
        var withoutComments = script.lines().filter(line -> !line.stripLeading().startsWith("--"))
                .collect(Collectors.joining("\n"));
        var statements = Arrays.stream(withoutComments.split(";")).map(String::strip).filter(s -> !s.isEmpty())
                .filter(s -> s.contains("directory_group")).toList();

        assertThat(statements).as("V41 no longer carries the directory_group dedupe this test replays").hasSize(4);
        statements.forEach(sql -> jdbc.getJdbcTemplate().execute(sql));
    }

    private void seedOrganization() {

        seedOrganization(ORG);
    }

    private void seedOrganization(String organizationId) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                + " VALUES (:id, :id, 'ENTERPRISE', :now, :now)", Map.of("id", organizationId, "now", WHEN));
    }

    private Long insertGroup(String scimId, String displayName, String reconciliationKey) {

        return insertGroup(ORG, scimId, displayName, reconciliationKey);
    }

    private Long insertGroup(String organizationId, String scimId, String displayName, String reconciliationKey) {

        return jdbc.queryForObject(
                "INSERT INTO directory_group (organization_id, scim_id, display_name, reconciliation_key,"
                        + " created_at, updated_at, version) VALUES (:org, :scimId, :name, :key, :now, :now, 0)"
                        + " RETURNING id",
                Map.of("org", organizationId, "scimId", scimId, "name", displayName, "key", reconciliationKey, "now",
                        WHEN),
                Long.class);
    }

    private void insertMember(Long groupId, String userScimId) {

        jdbc.update(
                "INSERT INTO directory_group_member (organization_id, group_id, user_scim_id, created_at, updated_at,"
                        + " version) VALUES (:org, :groupId, :userScimId, :now, :now, 0)",
                Map.of("org", ORG, "groupId", groupId, "userScimId", userScimId, "now", WHEN));
    }

    private List<Long> groupIds() {

        return jdbc.queryForList("SELECT id FROM directory_group WHERE organization_id = :org ORDER BY id",
                Map.of("org", ORG), Long.class);
    }

    private List<String> memberScimIdsOf(Long groupId) {

        return jdbc.queryForList("SELECT user_scim_id FROM directory_group_member WHERE group_id = :groupId",
                Map.of("groupId", groupId), String.class);
    }
}
