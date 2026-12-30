package dev.axonia.hub.application;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V116 is the expand half of moving a hub's card off {@code organization} into {@code hub_card}: it copies every hub's
 * card and leaves the old columns, their index and the old directory policy in place, so the instance still serving
 * during the deploy, and a rollback, find the schema they expect. It runs here for real, on this class's own Postgres:
 * Flyway migrates to V115, the organizations are seeded the way production held them, and V116 runs next. The database
 * stays at V116, because V117 takes the old columns away.
 */
class HubCardMigrationTest {

    private static final Timestamp CREATED = Timestamp.from(Instant.parse("2026-03-01T09:00:00Z"));
    private static final Timestamp UPDATED = Timestamp.from(Instant.parse("2026-09-01T09:00:00Z"));
    private static final HubCardMigrationDatabase DB = new HubCardMigrationDatabase();

    private static NamedParameterJdbcTemplate jdbc;

    @BeforeAll
    static void expandAroundTheOrganizationsProductionHeld() {

        DB.start();
        DB.migrateTo(HubCardMigrationDatabase.BEFORE_THE_CARD);
        jdbc = DB.asOwner();
        seed("rust-hub", "HUB", "PUBLIC", "All things Rust", 42L, "communities/1/badge/x.png", "#1AA6A0", "rust");
        seed("quiet-hub", "HUB", "PRIVATE", null, 3L, null, null, null);
        seed("acme", "ENTERPRISE", "PRIVATE", null, 0L, null, null, null);
        DB.migrateTo(HubCardMigrationDatabase.EXPANDED);
    }

    @AfterAll
    static void stop() {

        DB.stop();
    }

    @Test
    void everyHubsCardIsCopiedIntactAndNoEnterpriseGetsOne() {

        assertThat(jdbc.queryForList("SELECT * FROM hub_card WHERE organization_id = 'rust-hub'", Map.of()))
                .singleElement().satisfies(card -> {
                    assertThat(card).containsEntry("visibility", "PUBLIC").containsEntry("tagline", "All things Rust")
                            .containsEntry("member_count", 42L).containsEntry("badge_key", "communities/1/badge/x.png")
                            .containsEntry("accent_color", "#1AA6A0").containsEntry("public_address", "rust");
                    assertThat(((Timestamp) card.get("created_at")).toInstant()).isEqualTo(CREATED.toInstant());
                    assertThat(((Timestamp) card.get("updated_at")).toInstant()).isEqualTo(UPDATED.toInstant());
                });
        assertThat(jdbc.queryForList("SELECT * FROM hub_card WHERE organization_id = 'quiet-hub'", Map.of()))
                .singleElement().satisfies(card -> assertThat(card).containsEntry("visibility", "PRIVATE")
                        .containsEntry("member_count", 3L).containsEntry("public_address", null));
        assertThat(jdbc.queryForList("SELECT organization_id FROM hub_card WHERE organization_id = 'acme'", Map.of(),
                String.class)).isEmpty();
    }

    @Test
    void theOldColumnsStayAndTheReleaseBeforeStillReadsAndWritesThem() {

        assertThat(DB.columnsOf("organization")).contains("visibility", "tagline", "member_count", "badge_key",
                "accent_color", "public_address");
        assertThat(jdbc.queryForMap("""
                SELECT id, name, kind, visibility, tagline, member_count, badge_key, accent_color, public_address,
                       lifecycle_state, closed_at, closed_by, communications_enabled, created_at, updated_at
                FROM organization WHERE id = 'rust-hub'
                """, Map.of())).containsEntry("name", "Rust Hub").containsEntry("visibility", "PUBLIC")
                .containsEntry("tagline", "All things Rust").containsEntry("member_count", 42L)
                .containsEntry("badge_key", "communities/1/badge/x.png").containsEntry("accent_color", "#1AA6A0")
                .containsEntry("public_address", "rust");
        seed("go-hub", "HUB", "PUBLIC", "All things Go", 1L, null, null, "go");
        assertThat(jdbc.queryForObject("SELECT public_address FROM organization WHERE id = 'go-hub'", Map.of(),
                String.class)).isEqualTo("go");
    }

    @Test
    void theOldAddressIndexStillRefusesATakenAddress() {

        assertThatThrownBy(() -> seed("other-hub", "HUB", "PUBLIC", null, 1L, null, null, "rust"))
                .isInstanceOf(DuplicateKeyException.class).hasMessageContaining("uq_organization_public_address");
    }

    @Test
    void anOrganizationRegisteredWithoutTheCardColumnsTakesTheirOldDefaults() {

        // when
        jdbc.update("""
                INSERT INTO organization (id, name, kind, created_at, updated_at)
                VALUES ('new-shape', 'New Shape', 'ENTERPRISE', :created, :updated)
                """, new MapSqlParameterSource().addValue("created", CREATED).addValue("updated", UPDATED));

        // then
        assertThat(
                jdbc.queryForMap("SELECT visibility, member_count FROM organization WHERE id = 'new-shape'", Map.of()))
                .containsEntry("visibility", "PRIVATE").containsEntry("member_count", 0L);
    }

    @Test
    void theCardDirectoryPolicyServesTheAppRoleBesideTheOldOne() {

        var policy = jdbc.queryForMap("""
                SELECT array_to_string(roles, ',') AS roles, qual FROM pg_policies
                WHERE tablename = 'organization' AND policyname = 'organization_public_hub_card_directory'
                """, Map.of());
        assertThat(policy.get("roles")).isEqualTo("axonia_app");
        assertThat((String) policy.get("qual")).contains("hub_card");
        assertThat((String) jdbc.queryForObject("""
                SELECT qual FROM pg_policies
                WHERE tablename = 'organization' AND policyname = 'organization_public_hub_directory'
                """, Map.of(), String.class)).contains("visibility").doesNotContain("hub_card");
    }

    private static void seed(String id, String kind, String visibility, String tagline, long memberCount,
            String badgeKey, String accentColor, String publicAddress) {

        jdbc.update("""
                INSERT INTO organization (id, name, kind, visibility, tagline, member_count, badge_key, accent_color,
                                          public_address, created_at, updated_at)
                VALUES (:id, :name, :kind, :visibility, :tagline, :memberCount, :badgeKey, :accentColor,
                        :publicAddress, :created, :updated)
                """,
                new MapSqlParameterSource().addValue("id", id).addValue("name", "rust-hub".equals(id) ? "Rust Hub" : id)
                        .addValue("kind", kind).addValue("visibility", visibility).addValue("tagline", tagline)
                        .addValue("memberCount", memberCount).addValue("badgeKey", badgeKey)
                        .addValue("accentColor", accentColor).addValue("publicAddress", publicAddress)
                        .addValue("created", CREATED).addValue("updated", UPDATED));
    }
}
