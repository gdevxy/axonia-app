package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class JdbcConnectionTestTicketStoreTest {

    private static final ConnectionTestTicketEntity STORED = ConnectionTestTicketEntity.builder().id(1L)
            .organizationId("organizationId-value").ssoConnectionId(3L).keycloakIdpAlias("keycloakIdpAlias-value")
            .tokenHash("tokenHash-value").expiresAt(Instant.parse("2026-06-15T10:00:00Z"))
            .redeemedAt(Instant.parse("2026-07-16T10:00:00Z")).createdAt(Instant.parse("2026-08-17T10:00:00Z"))
            .updatedAt(Instant.parse("2026-09-18T10:00:00Z")).version(10L).build();

    @Mock
    private ConnectionTestTicketRepository repository;

    @InjectMocks
    private JdbcConnectionTestTicketStore sut;

    @Test
    void findByTokenHashMapsEveryColumn() {

        when(repository.findByTokenHash("hash")).thenReturn(Optional.of(STORED));

        assertThat(sut.findByTokenHash("hash")).get().usingRecursiveComparison().isEqualTo(STORED);
    }

    @Test
    void saveWritesEveryFieldAndAnswersWithWhatWasStored() {

        var captor = ArgumentCaptor.forClass(ConnectionTestTicketEntity.class);
        when(repository.save(captor.capture())).thenReturn(STORED);

        var actual = sut.save(JdbcConnectionTestTicketStore.toRecord(STORED));

        assertThat(captor.getValue()).usingRecursiveComparison().isEqualTo(STORED);
        assertThat(actual).usingRecursiveComparison().isEqualTo(STORED);
    }
}
