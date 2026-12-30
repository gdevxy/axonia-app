package dev.axonia.hub.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.hub.domain.CommunityInvite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The invite store's mapping onto the repository. {@link CommunityInviteRepositoryTest} holds the SQL itself. */
@MockitoSettings
class JdbcCommunityInviteStoreTest {

    private static final Instant CREATED = Instant.parse("2026-07-08T12:00:00Z");

    @Mock
    private CommunityInviteRepository repository;

    @InjectMocks
    private JdbcCommunityInviteStore sut;

    @Test
    void findByCodeMapsEveryColumn() {

        when(repository.findByCode("aB3xK9pQ2fZ")).thenReturn(Optional.of(entity()));

        assertThat(sut.findByCode("aB3xK9pQ2fZ")).contains(invite());
    }

    @Test
    void findIsScopedToTheOrganization() {

        when(repository.findByOrganizationIdAndId("rust-hub", 11L)).thenReturn(Optional.of(entity()));

        assertThat(sut.find("rust-hub", 11L)).contains(invite());
    }

    @Test
    void listNewestFirstReadsTheWholeHub() {

        when(repository.findByOrganizationIdOrderByCreatedAtDesc("rust-hub")).thenReturn(List.of(entity()));

        assertThat(sut.listNewestFirst("rust-hub")).containsExactly(invite());
    }

    @Test
    void listNewestFirstCreatedByReadsOneCreatorsLinks() {

        when(repository.findByOrganizationIdAndCreatedByOrderByCreatedAtDesc("rust-hub", "sub-1"))
                .thenReturn(List.of(entity()));

        assertThat(sut.listNewestFirstCreatedBy("rust-hub", "sub-1")).containsExactly(invite());
    }

    @Test
    void addSavesANewRowAndAnswersWhatWasStored() {

        // given
        when(repository.save(any())).thenReturn(entity());

        // when
        var actual = sut.add(invite().toBuilder().id(null).version(null).createdAt(null).updatedAt(null).build());

        // then
        var saved = ArgumentCaptor.forClass(CommunityInviteEntity.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getId()).isNull();
        assertThat(saved.getValue().getCode()).isEqualTo("aB3xK9pQ2fZ");
        assertThat(actual).isEqualTo(invite());
    }

    @Test
    void updateRoundTripsEveryColumn() {

        // when
        sut.update(invite());

        // then
        var saved = ArgumentCaptor.forClass(CommunityInviteEntity.class);
        verify(repository).save(saved.capture());
        assertThat(JdbcCommunityInviteStore.toInvite(saved.getValue())).isEqualTo(invite());
    }

    @Test
    void consumeUseIsTrueOnlyWhenARowWasUpdated() {

        when(repository.consumeUse(11L)).thenReturn(1);
        when(repository.consumeUse(12L)).thenReturn(0);

        assertThat(sut.consumeUse(11L)).isTrue();
        assertThat(sut.consumeUse(12L)).isFalse();
    }

    private static CommunityInvite invite() {
        return CommunityInvite.builder().id(11L).organizationId("rust-hub").code("aB3xK9pQ2fZ").createdBy("sub-1")
                .expiresAt(CREATED.plusSeconds(3600)).maxUses(5).useCount(2).revokedAt(CREATED.plusSeconds(60))
                .createdAt(CREATED).updatedAt(CREATED.plusSeconds(1)).version(3L).build();
    }

    private static CommunityInviteEntity entity() {
        return CommunityInviteEntity.builder().id(11L).organizationId("rust-hub").code("aB3xK9pQ2fZ").createdBy("sub-1")
                .expiresAt(CREATED.plusSeconds(3600)).maxUses(5).useCount(2).revokedAt(CREATED.plusSeconds(60))
                .createdAt(CREATED).updatedAt(CREATED.plusSeconds(1)).version(3L).build();
    }

    @Test
    void revokeAllDelegatesToTheRepository() {

        // when
        sut.revokeAll("rust-hub", CREATED);

        // then
        verify(repository).revokeAll("rust-hub", CREATED);
    }
}
