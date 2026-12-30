package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.application.SuccessionLinkSearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class JdbcSuccessionLinkStoreTest {

    private static final SuccessionLinkEntity STORED = SuccessionLinkEntity.builder().id(1L)
            .organizationId("organizationId-value").ssoConnectionId(3L).userId("userId-value")
            .matchedAddress("matchedAddress-value").matchedBy("matchedBy-value")
            .linkedAt(Instant.parse("2026-07-16T10:00:00Z")).createdAt(Instant.parse("2026-08-17T10:00:00Z"))
            .updatedAt(Instant.parse("2026-09-18T10:00:00Z")).version(10L).build();

    @Mock
    private SuccessionLinkRepository repository;

    @InjectMocks
    private JdbcSuccessionLinkStore sut;

    @Test
    void readsMapEveryRowTheRepositoryAnswers() {

        var search = SuccessionLinkSearch.builder().organizationId("acme").connectionId(2L).likeQuery("%%").limit(10)
                .offset(0).build();
        when(repository.findByOrganizationIdAndSsoConnectionIdAndUserId("acme", 2L, "u1"))
                .thenReturn(Optional.of(STORED));
        when(repository.search(search)).thenReturn(List.of(STORED));
        when(repository.countMatching("acme", 2L, "%%")).thenReturn(3L);
        when(repository.countByOrganizationIdAndSsoConnectionId("acme", 2L)).thenReturn(4L);

        assertThat(sut.findByOrganizationIdAndSsoConnectionIdAndUserId("acme", 2L, "u1")).get()
                .usingRecursiveComparison().isEqualTo(STORED);
        assertThat(sut.search(search)).singleElement().usingRecursiveComparison().isEqualTo(STORED);
        assertThat(sut.countMatching("acme", 2L, "%%")).isEqualTo(3L);
        assertThat(sut.countByOrganizationIdAndSsoConnectionId("acme", 2L)).isEqualTo(4L);
    }

    @Test
    void writesReachTheRepositoryWithEveryField() {

        var captor = ArgumentCaptor.forClass(SuccessionLinkEntity.class);
        when(repository.save(captor.capture())).thenReturn(STORED);

        var saved = sut.save(JdbcSuccessionLinkStore.toRecord(STORED));
        sut.delete(JdbcSuccessionLinkStore.toRecord(STORED));
        sut.purgeMatchesOf("acme", 2L);

        assertThat(captor.getValue()).usingRecursiveComparison().isEqualTo(STORED);
        assertThat(saved).usingRecursiveComparison().isEqualTo(STORED);
        verify(repository).delete(argThat(deleted -> {
            assertThat(deleted).usingRecursiveComparison().isEqualTo(STORED);
            return true;
        }));
        verify(repository).purgeMatchesOf("acme", 2L);
    }
}
