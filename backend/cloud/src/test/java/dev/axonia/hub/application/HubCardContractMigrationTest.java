package dev.axonia.hub.application;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V117 is the contract half of the hub card move: it gives a card to any hub that has none, counts every hub's members
 * again, and drops the six card columns, their address index and the directory policy that read them off
 * {@code organization}. It runs here for real, on this class's own Postgres: Flyway migrates to V116, the rows are
 * seeded in every shape the expand deploy could leave, and V117 runs next.
 */
class HubCardContractMigrationTest {

    private static final HubCardMigrationDatabase DB = new HubCardMigrationDatabase();

    private static NamedParameterJdbcTemplate jdbc;
    private static Integer closedHubRowsReadableBeforeTheContract;

    @BeforeAll
    static void contractAroundWhatTheExpandDeployLeft() {

        DB.start();
        DB.migrateTo(HubCardMigrationDatabase.EXPANDED);
        jdbc = DB.asOwner();
        seedRegistryRowsThePreviousReleaseWrote();
        seedHubsTheCurrentReleaseRegistered();
        seedCards();
        seedMembers();
        closedHubRowsReadableBeforeTheContract = rowsReadableWithNoScope("closed-hub");
        DB.migrateTo(HubCardMigrationDatabase.CONTRACTED);
    }

    @AfterAll
    static void stop() {

        DB.stop();
    }

    @Test
    void aHubRegisteredWhileTheExpandRanGetsTheCardItsOldColumnsDescribe() {

        assertThat(jdbc.queryForList("SELECT * FROM hub_card WHERE organization_id = 'late-hub'", Map.of()))
                .singleElement().satisfies(card -> {
                    assertThat(card).containsEntry("visibility", "PUBLIC").containsEntry("tagline", "Registered late")
                            .containsEntry("member_count", 1L)
                            .containsEntry("badge_key", "communities/9/badge/late.png")
                            .containsEntry("accent_color", "#1AA6A0").containsEntry("public_address", "late");
                    assertThat(instant(card.get("created_at"))).isEqualTo(Instant.parse("2026-09-27T10:00:00Z"));
                    assertThat(instant(card.get("updated_at"))).isEqualTo(Instant.parse("2026-09-27T10:00:00Z"));
                });
    }

    @Test
    void aLateHubWhoseAddressACardAlreadyHoldsTakesTheFirstFreeNumberedOne() {

        assertThat(address("late-rust")).isEqualTo("rust-4");
        assertThat(address("rust-hub")).isEqualTo("rust");
        assertThat(address("rust-two")).isEqualTo("rust-2");
    }

    @Test
    void aNumberedAddressAnotherLateHubStillHoldsOnItsOldColumnIsNotFree() {

        // then
        assertThat(address("late-rust-three")).isEqualTo("rust-3");
        assertThat(address("late-rust")).isNotEqualTo("rust-3");
    }

    @Test
    void anExistingCardIsNeverOverwrittenFromTheOldColumns() {

        assertThat(jdbc.queryForList("SELECT * FROM hub_card WHERE organization_id = 'edited-hub'", Map.of()))
                .singleElement().satisfies(card -> {
                    assertThat(card).containsEntry("tagline", "New tagline").containsEntry("badge_key", "new.png")
                            .containsEntry("accent_color", "#222222").containsEntry("member_count", 2L);
                    assertThat(instant(card.get("updated_at"))).isEqualTo(Instant.parse("2026-09-28T09:00:00Z"));
                });
    }

    @Test
    void aCountTheOldColumnTookIsCountedAgainFromTheMemberships() {

        assertThat(jdbc.queryForMap(
                "SELECT member_count, updated_at FROM hub_card WHERE organization_id = 'drifted-hub'", Map.of()))
                .satisfies(card -> {
                    assertThat(card).containsEntry("member_count", 3L);
                    assertThat(instant(card.get("updated_at"))).isEqualTo(Instant.parse("2026-09-01T09:00:00Z"));
                });
    }

    @Test
    void aCardWithNoMembershipCountsNobody() {

        assertThat(jdbc.queryForObject("SELECT member_count FROM hub_card WHERE organization_id = 'empty-hub'",
                Map.of(), Long.class)).isZero();
    }

    @Test
    void anEnterpriseGetsNoCard() {

        assertThat(jdbc.queryForList("SELECT organization_id FROM hub_card WHERE organization_id = 'acme'", Map.of(),
                String.class)).isEmpty();
    }

    @Test
    void theRegistryKeepsNoCardColumnIndexOrPolicy() {

        assertThat(DB.columnsOf("organization")).containsExactlyInAnyOrder("id", "name", "kind", "lifecycle_state",
                "closed_at", "closed_by", "communications_enabled", "created_at", "updated_at");
        assertThat(jdbc.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'organization'", Map.of(),
                String.class)).doesNotContain("uq_organization_public_address");
        assertThat(jdbc.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'hub_card'", Map.of(),
                String.class)).contains("uq_hub_card_public_address");
        assertThat(jdbc.queryForList(
                "SELECT policyname FROM pg_policies WHERE schemaname = 'public' AND tablename = 'organization'",
                Map.of(), String.class)).containsExactlyInAnyOrder("organization_isolation", "backoffice_read",
                        "communication_read", "organization_public_hub_card_directory");
    }

    /**
     * {@code closed-hub} was public when V116 copied it and was made private on its card alone. Until the contract, the
     * old directory policy still read {@code organization.visibility} and kept its registry row readable from any
     * scope, which the first assertion pins so the second cannot pass vacuously.
     */
    @Test
    void aHubMadePrivateOnItsCardIsNoLongerReadableAcrossOrganizations() {

        assertThat(closedHubRowsReadableBeforeTheContract).isEqualTo(1);
        assertThat(rowsReadableWithNoScope("closed-hub")).isZero();
    }

    @Test
    void aPublicHubStaysReadableAcrossOrganizations() {

        assertThat(rowsReadableWithNoScope("rust-hub")).isEqualTo(1);
        assertThat(rowsReadableWithNoScope("late-hub")).isEqualTo(1);
    }

    /** As the runtime role with the new Organization in scope, so the insert passes the isolation policy's check. */
    @Test
    void anOrganizationIsStillRegisteredTheWayTheServingReleaseDoes() {

        // when
        var actual = DB.asAppWithNoScope().getJdbcTemplate().execute((ConnectionCallback<String>) connection -> {
            try (var statement = connection.createStatement()) {
                statement.execute("SELECT set_config('app.current_org', 'after-contract', false)");
                statement.executeUpdate("""
                        INSERT INTO organization (id, name, kind, lifecycle_state, closed_at, closed_by,
                                                  communications_enabled, created_at, updated_at)
                        VALUES ('after-contract', 'After Contract', 'ENTERPRISE', 'ACTIVE', NULL, NULL, true,
                                now(), now())
                        """);
                try (var rows = statement.executeQuery("SELECT name FROM organization WHERE id = 'after-contract'")) {
                    return rows.next() ? rows.getString(1) : null;
                }
            }
        });

        // then
        assertThat(actual).isEqualTo("After Contract");
        assertThat(rowsReadableWithNoScope("after-contract")).isZero();
    }

    /** What the release before V116 wrote: the card on the registry row itself. */
    private static void seedRegistryRowsThePreviousReleaseWrote() {

        jdbc.getJdbcTemplate().execute("""
                INSERT INTO organization (id, name, kind, visibility, tagline, member_count, badge_key, accent_color,
                                          public_address, created_at, updated_at) VALUES
                  ('late-hub', 'Late Hub', 'HUB', 'PUBLIC', 'Registered late', 1, 'communities/9/badge/late.png',
                   '#1AA6A0', 'late', '2026-09-27T10:00:00Z', '2026-09-27T10:00:00Z'),
                  ('late-rust', 'Rust', 'HUB', 'PUBLIC', NULL, 1, NULL, NULL, 'rust',
                   '2026-09-27T10:01:00Z', '2026-09-27T10:01:00Z'),
                  ('late-rust-three', 'Rust 3', 'HUB', 'PUBLIC', NULL, 1, NULL, NULL, 'rust-3',
                   '2026-09-27T10:02:00Z', '2026-09-27T10:02:00Z'),
                  ('edited-hub', 'Edited Hub', 'HUB', 'PUBLIC', 'Old tagline', 2, 'old.png', '#111111', 'edited',
                   '2026-03-01T09:00:00Z', '2026-09-28T12:00:00Z'),
                  ('drifted-hub', 'Drifted Hub', 'HUB', 'PRIVATE', NULL, 43, NULL, NULL, NULL,
                   '2026-03-01T09:00:00Z', '2026-09-01T09:00:00Z'),
                  ('closed-hub', 'Closed Hub', 'HUB', 'PUBLIC', NULL, 1, NULL, NULL, 'closed',
                   '2026-03-01T09:00:00Z', '2026-09-01T09:00:00Z'),
                  ('acme', 'Acme', 'ENTERPRISE', 'PRIVATE', NULL, 0, NULL, NULL, NULL,
                   '2026-03-01T09:00:00Z', '2026-09-01T09:00:00Z')
                """);
    }

    /** What the release since V116 writes: a registry row that names no card column. */
    private static void seedHubsTheCurrentReleaseRegistered() {

        jdbc.getJdbcTemplate().execute("""
                INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES
                  ('rust-hub', 'Rust', 'HUB', '2026-09-28T08:00:00Z', '2026-09-28T08:00:00Z'),
                  ('rust-two', 'Rust 2', 'HUB', '2026-09-28T08:05:00Z', '2026-09-28T08:05:00Z'),
                  ('empty-hub', 'Empty Hub', 'HUB', '2026-09-28T08:10:00Z', '2026-09-28T08:10:00Z')
                """);
    }

    /**
     * {@code late-hub}, {@code late-rust} and {@code late-rust-three} have none: the previous release registered them
     * while V116 ran. {@code edited-hub}'s card was edited after V116, and its registry row was written again later
     * still, as a suspension or the communications switch does. {@code drifted-hub}'s counter was bumped on the old
     * column.
     */
    private static void seedCards() {

        jdbc.getJdbcTemplate().execute("""
                INSERT INTO hub_card (organization_id, visibility, tagline, member_count, badge_key, accent_color,
                                      public_address, created_at, updated_at) VALUES
                  ('rust-hub', 'PUBLIC', 'All things Rust', 2, NULL, NULL, 'rust',
                   '2026-09-28T08:00:00Z', '2026-09-28T08:00:00Z'),
                  ('rust-two', 'PUBLIC', NULL, 1, NULL, NULL, 'rust-2',
                   '2026-09-28T08:05:00Z', '2026-09-28T08:05:00Z'),
                  ('empty-hub', 'PRIVATE', NULL, 7, NULL, NULL, NULL,
                   '2026-09-28T08:10:00Z', '2026-09-28T08:10:00Z'),
                  ('edited-hub', 'PUBLIC', 'New tagline', 2, 'new.png', '#222222', 'edited',
                   '2026-03-01T09:00:00Z', '2026-09-28T09:00:00Z'),
                  ('drifted-hub', 'PRIVATE', NULL, 42, NULL, NULL, NULL,
                   '2026-03-01T09:00:00Z', '2026-09-01T09:00:00Z'),
                  ('closed-hub', 'PRIVATE', NULL, 1, NULL, NULL, NULL,
                   '2026-03-01T09:00:00Z', '2026-09-20T09:00:00Z')
                """);
    }

    private static void seedMembers() {

        members("late-hub", "ann");
        members("late-rust", "ann");
        members("late-rust-three", "ann");
        members("rust-hub", "ann", "ben");
        members("rust-two", "ann");
        members("edited-hub", "ann", "ben");
        members("drifted-hub", "ann", "ben", "cy");
        members("closed-hub", "ann");
        members("acme", "ann", "ben");
    }

    /** One community per Organization, its slug the Organization's id, as a hub's is. */
    private static void members(String organizationId, String... userIds) {

        jdbc.update("""
                INSERT INTO community_kind (organization_id, label, created_at, updated_at, version)
                VALUES (:organizationId, 'Community of Practice', now(), now(), 0)
                """, Map.of("organizationId", organizationId));
        jdbc.update("""
                INSERT INTO communities (organization_id, slug, name, description, status, kind_id,
                                         created_at, updated_at, version)
                SELECT :organizationId, :organizationId, :organizationId, '', 'ACTIVE', k.id, now(), now(), 0
                FROM community_kind k WHERE k.organization_id = :organizationId
                """, Map.of("organizationId", organizationId));
        for (var userId : userIds) {
            jdbc.update("""
                    INSERT INTO memberships (organization_id, community_id, user_id, role, joined_at, updated_at,
                                             version)
                    SELECT :organizationId, c.id, :userId, 'MEMBER', now(), now(), 0
                    FROM communities c WHERE c.organization_id = :organizationId
                    """, Map.of("organizationId", organizationId, "userId", userId));
        }
    }

    private static Integer rowsReadableWithNoScope(String organizationId) {

        return DB.asAppWithNoScope().queryForObject("SELECT count(*) FROM organization WHERE id = :id",
                Map.of("id", organizationId), Integer.class);
    }

    private static String address(String organizationId) {

        return jdbc.queryForObject("SELECT public_address FROM hub_card WHERE organization_id = :id",
                Map.of("id", organizationId), String.class);
    }

    private static Instant instant(Object timestamp) {

        return ((Timestamp) timestamp).toInstant();
    }
}
