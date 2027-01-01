package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.JdbcTestSupport;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The card reads against the real schema. Run as the table owner, which bypasses row-level security, so these hold the
 * queries' own filters; {@code RlsIsolationTest} holds what the policies add on top.
 */
@Import(JdbcHubCards.class)
class JdbcHubCardsTest extends JdbcTestSupport {

    @Autowired
    private JdbcHubCards sut;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @BeforeEach
    void seed() {

        hub("hub-a", "Alpha", "PUBLIC", 2, "alpha");
        hub("hub-b", "Beta", "PUBLIC", 5, "beta");
        hub("hub-rust", "Rust Practitioners", "PUBLIC", 1, "rust");
        hub("hub-hidden", "Hidden Alpha", "PRIVATE", 9, null);
        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                + " VALUES ('acme', 'Alpha Enterprise', 'ENTERPRISE', now(), now())", Map.of());
    }

    @Test
    void card_joinsTheCardToItsOrganizationsName() {

        var actual = sut.card("hub-a").orElseThrow();

        assertThat(actual).isEqualTo(HubCard.builder().id("hub-a").name("Alpha").visibility(HubVisibility.PUBLIC)
                .tagline("About Alpha").memberCount(2L).badgeKey("badges/hub-a.png").accentColor("#1AA6A0")
                .publicAddress("alpha").build());
    }

    @Test
    void card_ofAnOrganizationWithNoCardIsAbsent() {

        assertThat(sut.card("acme")).isEmpty();
        assertThat(sut.card("ghost")).isEmpty();
    }

    @Test
    void cards_answersOnlyTheIdsThatHaveACard() {

        assertThat(sut.cards(List.of("hub-a", "hub-hidden", "acme", "ghost"))).extracting(HubCard::id)
                .containsExactlyInAnyOrder("hub-a", "hub-hidden");
    }

    @Test
    void cards_ofNoIdsIsEmptyWithoutAsking() {

        assertThat(sut.cards(List.of())).isEmpty();
    }

    @Test
    void publicCards_ordersByMemberCountThenName() {

        assertThat(sut.publicCards("")).extracting(HubCard::id).containsExactly("hub-b", "hub-a", "hub-rust");
    }

    @Test
    void publicCards_leavesOutPrivateHubsAndEnterprises() {

        assertThat(sut.publicCards("alpha")).extracting(HubCard::id).containsExactly("hub-a");
    }

    @Test
    void publicCards_filtersByNameCaseInsensitively() {

        assertThat(sut.publicCards("RUST")).extracting(HubCard::id).containsExactly("hub-rust");
    }

    @Test
    void publicCards_treatsTheQueryAsTextNotAPattern() {

        assertThat(sut.publicCards("%")).isEmpty();
        assertThat(sut.publicCards("_")).isEmpty();
    }

    @Test
    void publicCards_withNoQuerySearchesAllNames() {

        assertThat(sut.publicCards(null)).hasSize(3);
    }

    @Test
    void publicCard_answersAPublicHubOnly() {

        assertThat(sut.publicCard("hub-a")).map(HubCard::name).contains("Alpha");
        assertThat(sut.publicCard("hub-hidden")).isEmpty();
        assertThat(sut.publicCard("acme")).isEmpty();
    }

    @Test
    void publicCardByAddress_answersAPublicHubOnly() {

        assertThat(sut.publicCardByAddress("rust")).map(HubCard::id).contains("hub-rust");
        assertThat(sut.publicCardByAddress("never")).isEmpty();
        jdbc.update("UPDATE hub_card SET visibility = 'PRIVATE' WHERE organization_id = 'hub-rust'", Map.of());
        assertThat(sut.publicCardByAddress("rust")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "CLOSED"})
    void aHubThatStoppedServing_isNeitherListedNorShownNorOpenToJoin(String state) {

        jdbc.update("UPDATE organization SET lifecycle_state = :state WHERE id = 'hub-rust'", Map.of("state", state));

        assertThat(sut.publicCards("rust")).isEmpty();
        assertThat(sut.publicCard("hub-rust")).isEmpty();
        assertThat(sut.publicCardByAddress("rust")).isEmpty();
        assertThat(sut.card("hub-rust")).isPresent();
    }

    private void hub(String id, String name, String visibility, long memberCount, String address) {

        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at)"
                + " VALUES (:id, :name, 'HUB', now(), now())", Map.of("id", id, "name", name));
        jdbc.update("""
                INSERT INTO hub_card (organization_id, visibility, tagline, member_count, badge_key, accent_color,
                                      public_address, created_at, updated_at)
                VALUES (:id, :visibility, :tagline, :memberCount, :badgeKey, '#1AA6A0', :address, now(), now())
                """,
                new MapSqlParameterSource().addValue("id", id).addValue("visibility", visibility)
                        .addValue("tagline", "About " + name).addValue("memberCount", memberCount)
                        .addValue("badgeKey", "badges/" + id + ".png").addValue("address", address));
    }

    @Test
    void updateLook_replacesBadgeAndAccentOfACardThatIsThere() {

        sut.updateLook("hub-a", null, "#000000", Instant.parse("2026-07-28T00:00:00Z"));
        sut.updateLook("acme", "badges/acme.png", "#000000", Instant.parse("2026-07-28T00:00:00Z"));

        var card = sut.card("hub-a").orElseThrow();
        assertThat(card.badgeKey()).isNull();
        assertThat(card.accentColor()).isEqualTo("#000000");
        assertThat(card.tagline()).isEqualTo("About Alpha");
        assertThat(sut.card("acme")).isEmpty();
    }

    @Test
    void remove_takesTheAddressWithTheCard() {

        sut.remove("hub-a");

        assertThat(sut.card("hub-a")).isEmpty();
        assertThat(sut.publicCardByAddress("alpha")).isEmpty();
    }
}
