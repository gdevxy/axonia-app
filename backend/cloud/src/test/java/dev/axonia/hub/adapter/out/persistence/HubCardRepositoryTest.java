package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.JdbcTestSupport;
import dev.axonia.hub.domain.HubVisibility;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HubCardRepositoryTest extends JdbcTestSupport {

    private static final Instant BUMPED_AT = Instant.parse("2026-07-28T00:00:00Z");

    @Autowired
    private HubCardRepository sut;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void save_insertsANewCardAndStampsIt() {

        // given
        organization("hub-a");

        // when
        var actual = sut.save(card("hub-a").publicAddress("alpha").isNew(true).build());

        // then
        assertThat(actual.getId()).isEqualTo("hub-a");
        var reloaded = sut.findById("hub-a").orElseThrow();
        assertThat(reloaded.getVisibility()).isEqualTo(HubVisibility.PUBLIC);
        assertThat(reloaded.getPublicAddress()).isEqualTo("alpha");
        assertThat(reloaded.getMemberCount()).isEqualTo(1L);
        assertThat(reloaded.getCreatedAt()).isNotNull();
        assertThat(reloaded.getUpdatedAt()).isNotNull();
        assertThat(reloaded.isNew()).isFalse();
    }

    @Test
    void save_aCardWithNoOrganizationIsRefused() {

        assertThatThrownBy(() -> sut.save(card("ghost").isNew(true).build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void incrementMemberCount_isAtomic() {

        // given
        organization("hub-c");
        sut.save(card("hub-c").isNew(true).build());

        // when
        sut.incrementMemberCount("hub-c", BUMPED_AT);

        // then
        assertThat(sut.findById("hub-c").orElseThrow().getMemberCount()).isEqualTo(2L);
    }

    @Test
    void decrementMemberCount_dropsTheCounterAndFloorsAtZero() {

        // given - a hub with one member
        organization("hub-d");
        sut.save(card("hub-d").isNew(true).build());

        // when
        sut.decrementMemberCount("hub-d", BUMPED_AT);
        sut.decrementMemberCount("hub-d", BUMPED_AT);

        // then - floored, never negative
        assertThat(sut.findById("hub-d").orElseThrow().getMemberCount()).isZero();
    }

    /**
     * Asserted against a fixed {@link Instant}, never {@code isAfter}/{@code isAfterOrEqualTo}: Postgres {@code now()}
     * is {@code transaction_timestamp()}, the same value for every statement in a rolled-back {@code @DataJdbcTest}, so
     * an "after" assertion against SQL-side time can pass without the column having moved at all.
     */
    @Test
    void incrementMemberCount_bumpsUpdatedAt() {

        // given
        organization("hub-inc-updated");
        sut.save(card("hub-inc-updated").isNew(true).build());

        // when
        sut.incrementMemberCount("hub-inc-updated", BUMPED_AT);

        // then
        var reloaded = sut.findById("hub-inc-updated").orElseThrow();
        assertThat(reloaded.getUpdatedAt()).isEqualTo(BUMPED_AT);
    }

    /** A member leaving changes the card exactly as joining does; see {@link #incrementMemberCount_bumpsUpdatedAt}. */
    @Test
    void decrementMemberCount_bumpsUpdatedAt() {

        // given
        organization("hub-dec-updated");
        sut.save(card("hub-dec-updated").isNew(true).build());

        // when
        sut.decrementMemberCount("hub-dec-updated", BUMPED_AT);

        // then
        var reloaded = sut.findById("hub-dec-updated").orElseThrow();
        assertThat(reloaded.getUpdatedAt()).isEqualTo(BUMPED_AT);
    }

    @Test
    void existsByPublicAddress_reflectsPresence() {

        // given
        organization("hub-go");
        sut.save(card("hub-go").publicAddress("go").isNew(true).build());

        // then
        assertThat(sut.existsByPublicAddress("go")).isTrue();
        assertThat(sut.existsByPublicAddress("never")).isFalse();
    }

    @Test
    void save_duplicatePublicAddress_violatesUniqueIndex() {

        // given
        organization("hub-dup-1");
        organization("hub-dup-2");
        sut.save(card("hub-dup-1").publicAddress("dup").isNew(true).build());

        // when / then
        assertThatThrownBy(() -> sut.save(card("hub-dup-2").publicAddress("dup").isNew(true).build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void save_allowsManyPrivateCardsWithNoAddress() {

        // given
        organization("hub-private-1");
        organization("hub-private-2");
        sut.save(card("hub-private-1").visibility(HubVisibility.PRIVATE).isNew(true).build());

        // when / then - no violation
        assertThat(sut.save(card("hub-private-2").visibility(HubVisibility.PRIVATE).isNew(true).build()).getId())
                .isEqualTo("hub-private-2");
    }

    @Test
    void deletingTheOrganizationTakesItsCardWithIt() {

        // given
        organization("hub-gone");
        sut.save(card("hub-gone").isNew(true).build());

        // when
        jdbc.update("DELETE FROM organization WHERE id = :id", Map.of("id", "hub-gone"));

        // then
        assertThat(sut.findById("hub-gone")).isEmpty();
    }

    private static HubCardEntity.HubCardEntityBuilder card(String organizationId) {
        return HubCardEntity.builder().organizationId(organizationId).visibility(HubVisibility.PUBLIC).memberCount(1L);
    }

    private void organization(String id) {
        jdbc.update("INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES (:id, :id, 'HUB', now(), "
                + "now())", Map.of("id", id));
    }
}
