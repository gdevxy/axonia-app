package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The card writes, mapped onto the repository. {@link JdbcHubCardsTest} holds the reads against the real schema. */
@MockitoSettings
class JdbcHubCardsWriteTest {

    private static final Instant NOW = Instant.parse("2026-07-28T00:00:00Z");

    @Mock
    private NamedParameterJdbcTemplate jdbc;

    @Mock
    private HubCardRepository repository;

    @InjectMocks
    private JdbcHubCards sut;

    @Test
    void addInsertsANewCard() {

        // when
        sut.add(HubCard.builder().id("rust-hub").name("Rust Hub").visibility(HubVisibility.PUBLIC)
                .tagline("All things Rust").publicAddress("rust").memberCount(1L).build());

        // then
        var saved = ArgumentCaptor.forClass(HubCardEntity.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().isNew()).isTrue();
        assertThat(saved.getValue().getId()).isEqualTo("rust-hub");
        assertThat(saved.getValue().getVisibility()).isEqualTo(HubVisibility.PUBLIC);
        assertThat(saved.getValue().getTagline()).isEqualTo("All things Rust");
        assertThat(saved.getValue().getPublicAddress()).isEqualTo("rust");
        assertThat(saved.getValue().getMemberCount()).isEqualTo(1L);
        assertThat(saved.getValue().getBadgeKey()).isNull();
        assertThat(saved.getValue().getAccentColor()).isNull();
    }

    @Test
    void publicAddressTakenAsksTheRepository() {

        when(repository.existsByPublicAddress("rust")).thenReturn(true);

        assertThat(sut.publicAddressTaken("rust")).isTrue();
    }

    @Test
    void updateTaglineReplacesTheTaglineOfTheExistingCard() {

        // given
        when(repository.findById("rust-hub")).thenReturn(Optional.of(existing()));

        // when
        sut.updateTagline("rust-hub", "systems talk");

        // then - an UPDATE of the existing card, the tagline replaced and the rest untouched
        verify(repository).save(argThat(card -> !card.isNew() && "systems talk".equals(card.getTagline())
                && card.getMemberCount() == 3L && "rust".equals(card.getPublicAddress())));
    }

    @Test
    void updateLookReplacesTheBadgeAndAccent() {

        // given
        when(repository.findById("rust-hub")).thenReturn(Optional.of(existing()));

        // when
        sut.updateLook("rust-hub", "communities/1/badge/x.png", "#1AA6A0");

        // then
        verify(repository).save(argThat(card -> !card.isNew() && "communities/1/badge/x.png".equals(card.getBadgeKey())
                && "#1AA6A0".equals(card.getAccentColor()) && "old tagline".equals(card.getTagline())));
    }

    @Test
    void aCardThatVanishedIsABrokenInvariant() {

        // given
        when(repository.findById("ghost")).thenReturn(Optional.empty());

        // then
        assertThatThrownBy(() -> sut.updateLook("ghost", null, null)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ghost");
        assertThatThrownBy(() -> sut.updateTagline("ghost", null)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ghost");
        verify(repository, never()).save(any());
    }

    @Test
    void membersAreCountedOnTheCard() {

        sut.incrementMemberCount("rust-hub", NOW);
        sut.decrementMemberCount("rust-hub", NOW);

        verify(repository).incrementMemberCount("rust-hub", NOW);
        verify(repository).decrementMemberCount("rust-hub", NOW);
    }

    private static HubCardEntity existing() {
        return HubCardEntity.builder().organizationId("rust-hub").visibility(HubVisibility.PUBLIC)
                .tagline("old tagline").memberCount(3L).publicAddress("rust").build();
    }
}
